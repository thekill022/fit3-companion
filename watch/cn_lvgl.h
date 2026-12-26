/* SPDX-License-Identifier: Apache-2.0 */
/* cn_lvgl.h: firmware functions of R390XXU0AZA3 that fit3-toolkit's ui.h does not list.
 *
 * Lines (tools/probe_line.py, tools/render_lines.py, on the stock image in fit3-toolkit's emulator):
 *   lv_line_create allocates the 52-byte lv_line_t; lv_line_set_points stores the array at +44 and the count at +48;
 *   the style setters pass LVGL 8.3's property ids LINE_WIDTH 0x49, LINE_ROUNDED 0x4c, LINE_COLOR 0x4d.
 *   This build uses LV_USE_LARGE_COORD: a point is two int32 (8 bytes), not two int16.
 *   A line's LV_SIZE_CONTENT size does not resolve (it comes out as LV_COORD_MAX and nothing is drawn): give every
 *   line an explicit size. Rounded ends leave notches; flat ends draw cleanly.
 *
 * Screen (disassembly; the same calls keep FitNav's map on, on real watches):
 *   0x2c224f18 writes the tick into the window manager's activity stamp (+0xb8) unconditionally;
 *   the 0x2c224f2c helper skips that while the flag at +0xb6 is set, so it does not keep an app on.
 *   0x2c224d60 / 0x2c224d6c set / read the byte at +0xe7 that stops the screen-off policy (timeout and wrist-down). */
#ifndef CN_LVGL_H
#define CN_LVGL_H
typedef signed short i16;
typedef struct { i32 x, y; } lv_point32_t;

#define lv_line_create(p)           F(0x2c296654, lv_obj_t *, (lv_obj_t *))(p)
#define lv_line_set_points(o, p, n) F(0x2c29666c, void, (lv_obj_t *, const lv_point32_t *, u16))(o, p, n)
#define set_line_width(o, v)        F(0x2c27d60a, void, (lv_obj_t *, i32, u32))(o, v, 0)
#define set_line_rounded(o, v)      F(0x2c27d628, void, (lv_obj_t *, i32, u32))(o, v, 0)
#define set_line_color(o, c)        F(0x2c27d632, void, (lv_obj_t *, u16, u32))(o, c, 0)

#define screen_note_activity()      F(0x2c224f18, void, (void))()
#define screen_off_disabled()       F(0x2c224d6c, u8, (void))()
#define screen_set_off_disabled(v)  F(0x2c224d60, void, (u32))(v)
#endif
