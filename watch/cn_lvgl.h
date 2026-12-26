/* SPDX-License-Identifier: Apache-2.0 */
/* cn_lvgl.h: firmware functions of R390XXU0AZA3 that fit3-toolkit's ui.h does not list.
 * Checked in the fit3-toolkit emulator on the stock image (tools/probe_line.py):
 *   lv_line_create allocates the 52-byte lv_line_t; lv_line_set_points stores the array at +44 and the count at +48;
 *   the three style setters pass LVGL 8.3's property ids LINE_WIDTH 0x49, LINE_ROUNDED 0x4c, LINE_COLOR 0x4d.
 * wm_touch_keepalive is listed as verified in fit3-toolkit's docs/symbols.csv. */
#ifndef CN_LVGL_H
#define CN_LVGL_H
typedef signed short i16;

#define lv_line_create(p)           F(0x2c296654, lv_obj_t *, (lv_obj_t *))(p)
#define lv_line_set_points(o, p, n) F(0x2c29666c, void, (lv_obj_t *, const void *, u16))(o, p, n)
#define set_line_width(o, v)        F(0x2c27d60a, void, (lv_obj_t *, i32, u32))(o, v, 0)
#define set_line_rounded(o, v)      F(0x2c27d628, void, (lv_obj_t *, i32, u32))(o, v, 0)
#define set_line_color(o, c)        F(0x2c27d632, void, (lv_obj_t *, u16, u32))(o, c, 0)
#define wm_touch_keepalive()        F(0x2c224f2c, void, (void))()   /* resets the screen-off timer */
#endif
