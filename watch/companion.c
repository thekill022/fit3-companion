/* SPDX-License-Identifier: Apache-2.0 */
/* companion.c: Fit3 Companion, an app for fit3-toolkit's Application Hub on the Galaxy Fit3 (R390XXU0AZA3).
 *
 * The phone app writes a "scene" (cn_scene.h) about every two seconds: boxes, polylines and labels in screen pixels.
 * This app reads the newest valid scene and draws it with a fixed pool of LVGL objects. No maths, no maps on the watch.
 * Rules of the toolkit: no globals, no libc; all state lives in one app_malloc block. */
#include "ui.h"
#include "cn_lvgl.h"
#include "cn_scene.h"

#define TICK_MS 400
#define STALE_MS 20000 /* no new scene for this long: show "Waiting for phone..." and let the screen sleep */
#define AWAKE_EVERY 3   /* ticks between activity stamps: 1.2 s, below the shortest (5 s) screen timeout */
#define FONT_COUNT 11  /* ROBOTO_MEDIUM(0..10) */

typedef struct {
    u32 file[(CN_FILE_MAX + 3) / 4];   /* the scene file being read */
    lv_point32_t pts[2][CN_MAX_PTS];   /* the points, widened; the lines show one set while the other is filled */
    u8 cur, have, vib_seq, flags;
    u8 awake, off_was_disabled, awake_ticks, pad;
    u32 seq, last_new;
    lv_obj_t *rect[CN_MAX_RECTS], *line[CN_MAX_LINES], *label[CN_MAX_LABELS];
    u8 label_font[CN_MAX_LABELS];
    char label_txt[CN_MAX_LABELS][TXT_MAX];
    lv_obj_t *wait_title, *wait_body, *stale;
    lv_timer_t *timer;
} Comp;

/* ---- reading a scene file ---- */

static u32 read_file(const char *path, void *dst, u32 max) {
    i32 fd = f_open(path, "r");
    if (fd < 0) return 0;
    u32 got = 0;
    while (got < max) {
        i32 r = f_read(fd, (u8 *)dst + got, max - got);
        if (r <= 0) break;
        got += (u32)r;
    }
    f_close(fd);
    return got;
}

static u32 scene_size(const CnHead *h) {
    return 16u + 12u * h->n_rects + 4u * h->n_lines + 4u * h->n_pts + 38u * h->n_labels + 4u;
}

static int head_ok(const CnHead *h) {
    return h->magic == CN_MAGIC && h->n_rects <= CN_MAX_RECTS && h->n_lines <= CN_MAX_LINES && h->n_pts <= CN_MAX_PTS && h->n_labels <= CN_MAX_LABELS;
}

/* the whole file in `dst`: sizes, point counts and the CRC must all agree */
static int scene_ok(const u8 *b, u32 got) {
    const CnHead *h = (const CnHead *)b;
    if (got < 20 || !head_ok(h) || scene_size(h) != got) return 0;
    const CnLine *ln = (const CnLine *)(b + 16 + 12 * h->n_rects);
    u32 total = 0;
    for (u32 i = 0; i < h->n_lines; i++) total += ln[i].n;
    if (total != h->n_pts) return 0;
    u32 crc = b[got - 4] | (u32)b[got - 3] << 8 | (u32)b[got - 2] << 16 | (u32)b[got - 1] << 24;
    return crc32_update(0, b, got - 4) == crc;
}

/* ---- drawing ---- */

static void hide(lv_obj_t *o) { lv_obj_add_flag(o, FL_HIDDEN); }
static void show(lv_obj_t *o) { lv_obj_clear_flag(o, FL_HIDDEN); }

static void apply(Comp *s, const u8 *b) {
    const CnHead *h = (const CnHead *)b;
    lv_point32_t *dst = s->pts[s->cur ^ 1];
    const CnRect *rc = (const CnRect *)(b + 16);
    const CnLine *ln = (const CnLine *)(b + 16 + 12 * h->n_rects);
    const CnPoint *pt = (const CnPoint *)(b + 16 + 12 * h->n_rects + 4 * h->n_lines);
    const CnLabel *lb = (const CnLabel *)(b + 16 + 12 * h->n_rects + 4 * h->n_lines + 4 * h->n_pts);

    for (u32 i = 0; i < CN_MAX_RECTS; i++) {
        lv_obj_t *o = s->rect[i];
        if (i >= h->n_rects) { hide(o); continue; }
        lv_obj_set_pos(o, rc[i].x, rc[i].y); lv_obj_set_size(o, rc[i].w, rc[i].h);
        set_bg_color(o, rc[i].color); set_radius(o, rc[i].radius);
        show(o);
    }
    u32 first = 0;
    for (u32 i = 0; i < CN_MAX_LINES; i++) {
        lv_obj_t *o = s->line[i];
        if (i >= h->n_lines || ln[i].n < 2) { hide(o); if (i < h->n_lines) first += ln[i].n; continue; }
        for (u32 k = 0; k < ln[i].n; k++) { dst[first + k].x = pt[first + k].x; dst[first + k].y = pt[first + k].y; }
        set_line_color(o, ln[i].color); set_line_width(o, ln[i].width);
        lv_line_set_points(o, dst + first, ln[i].n);
        first += ln[i].n;
        show(o);
    }
    for (u32 i = 0; i < CN_MAX_LABELS; i++) {
        lv_obj_t *o = s->label[i];
        if (i >= h->n_labels) { hide(o); continue; }
        char t[TXT_MAX];
        u32 k = 0;
        while (k < TXT_MAX - 1 && k < CN_TEXT && lb[i].text[k]) { t[k] = lb[i].text[k]; k++; }
        t[k] = 0;
        u8 f = lb[i].font < FONT_COUNT ? lb[i].font : 8;
        if (f != s->label_font[i]) { set_text_font(o, ROBOTO_MEDIUM(f)); s->label_font[i] = f; }
        lv_obj_set_pos(o, lb[i].x, lb[i].y); lv_obj_set_width(o, lb[i].w);
        set_text_color(o, lb[i].color); set_text_align(o, lb[i].align);
        set_txt(o, s->label_txt[i], t);
        show(o);
    }
}

/* ---- keeping the screen on while scenes arrive ---- */

static void stay_awake(Comp *s, int on) {
    if (on && !s->awake) { s->off_was_disabled = screen_off_disabled(); screen_set_off_disabled(1); s->awake = 1; s->awake_ticks = 0; }
    if (!on && s->awake) { screen_set_off_disabled(s->off_was_disabled); s->awake = 0; }
    if (on && s->awake_ticks++ % AWAKE_EVERY == 0) screen_note_activity();
}

/* ---- the timer: look for a newer scene, keep the screen on, notice a silent phone ---- */

static void comp_tick(lv_timer_t *t) {
    Comp *s = (Comp *)timer_user_data(t);
    const char *paths[2] = { CN_PATH0, CN_PATH1 };
    CnHead hd;
    int best = -1; u32 best_seq = 0;
    for (int i = 0; i < 2; i++) {
        if (read_file(paths[i], &hd, sizeof hd) != sizeof hd || !head_ok(&hd)) continue;
        if (s->have && (i32)(hd.seq - s->seq) <= 0) continue;  /* not newer than what is shown */
        if (best < 0 || (i32)(hd.seq - best_seq) > 0) { best = i; best_seq = hd.seq; }
    }
    if (best >= 0) {
        u8 *f = (u8 *)s->file;
        u32 got = read_file(paths[best], f, CN_FILE_MAX);
        if (scene_ok(f, got)) {
            const CnHead *h = (const CnHead *)f;
            if (s->have && h->vib_seq != s->vib_seq && h->vib_id) motor_once(h->vib_id, 1);
            if ((h->flags ^ s->flags) & CN_FLAG_LANG_ID || !s->have)
                lv_label_set_text(s->stale, h->flags & CN_FLAG_LANG_ID ? "Menunggu HP..." : "Waiting for phone...");
            s->vib_seq = h->vib_seq; s->flags = h->flags;
            apply(s, f);                      /* the lines now point into pts[cur ^ 1]; the other set is free */
            s->cur ^= 1; s->seq = h->seq; s->last_new = lv_tick_get();
            if (!s->have) { s->have = 1; hide(s->wait_title); hide(s->wait_body); }
        }
    }
    int fresh = s->have && lv_tick_get() - s->last_new < STALE_MS;
    if (s->have) { if (fresh) hide(s->stale); else show(s->stale); }
    stay_awake(s, fresh && (s->flags & CN_FLAG_KEEP_AWAKE));
}

/* ---- the app ---- */

static void *comp_create(lv_obj_t *root) {
    Comp *s = (Comp *)app_malloc(sizeof(Comp));
    if (!s) return 0;
    fill8(s, 0, sizeof(Comp));
    for (u32 i = 0; i < CN_RECTS_UNDER; i++) { s->rect[i] = mk_box(root, 0, 0, 10, 10, 0, C_CARD); hide(s->rect[i]); }
    for (u32 i = 0; i < CN_MAX_LINES; i++) {
        lv_obj_t *o = lv_line_create(root);
        lv_obj_set_pos(o, 0, 0); lv_obj_set_size(o, SCREEN_W, SCREEN_H); /* LV_SIZE_CONTENT does not resolve for lines */
        lv_obj_clear_flag(o, FL_CLICKABLE); set_line_rounded(o, 0); hide(o);
        s->line[i] = o;
    }
    for (u32 i = CN_RECTS_UNDER; i < CN_MAX_RECTS; i++) { s->rect[i] = mk_box(root, 0, 0, 10, 10, 0, C_CARD); hide(s->rect[i]); }
    for (u32 i = 0; i < CN_MAX_LABELS; i++) {
        s->label[i] = mk_text(root, 0, 0, SCREEN_W, FT_SMALL, C_WHITE, ALIGN_CENTER, "");
        s->label_font[i] = 8; hide(s->label[i]);
    }
    s->wait_title = mk_text(root, 0, 140, SCREEN_W, FT_NAME, C_WHITE, ALIGN_CENTER, "Fit3 Companion");
    s->wait_body = mk_text(root, 16, 190, SCREEN_W - 32, FT_SMALL, C_MUTED, ALIGN_CENTER, "Open the phone app and pick a place");
    s->stale = mk_text(root, 0, 372, SCREEN_W, FT_SMALL, C_WARN, ALIGN_CENTER, "Waiting for phone...");
    hide(s->stale);
    s->timer = lv_timer_create(comp_tick, TICK_MS, s);
    comp_tick(s->timer);
    return s;
}

static int comp_back(void *st) { (void)st; return 0; }

static void comp_destroy(void *st) {
    Comp *s = (Comp *)st;
    stay_awake(s, 0);                     /* give the screen-off setting back */
    if (s->timer) lv_timer_del(s->timer);
    s->timer = 0;
    app_free(s);
}

APP_EXPORT(companion, "Companion", 0, comp_create, comp_back, comp_destroy)
