/* SPDX-License-Identifier: Apache-2.0 */
/* cn_scene.h: the "scene" file the phone writes and the watch draws (README.md, "Cara kerja").
 *
 * The phone does every calculation (route, map projection, text) and sends finished screen
 * coordinates; the watch only draws boxes, polylines and labels. Two files alternate
 * (/user/cnsc0.dat and /user/cnsc1.dat, slot = seq & 1) so a half-written file is never shown:
 * the watch takes the valid file with the newest sequence number.
 *
 * Layout, little endian, no padding between parts:
 *   CnHead                       16 bytes
 *   CnRect   x n_rects           12 bytes each (boxes and round dots)
 *   CnLine   x n_lines            4 bytes each
 *   CnPoint  x n_pts              4 bytes each (the lines' points, one after the other)
 *   CnLabel  x n_labels          38 bytes each
 *   u32 crc32 (zlib) of everything before it */
#ifndef CN_SCENE_H
#define CN_SCENE_H

#define CN_MAGIC 0x31534e43u /* "CNS1" */
#define CN_MAX_RECTS 12
#define CN_RECTS_UNDER 4 /* boxes 0..3 are drawn under the lines (backgrounds), 4..11 above them (dots) */
#define CN_MAX_LINES 24
#define CN_MAX_PTS 400
#define CN_MAX_LABELS 8
#define CN_TEXT 28
#define CN_PATH0 "/user/cnsc0.dat"
#define CN_PATH1 "/user/cnsc1.dat"

#define CN_FLAG_KEEP_AWAKE 1u /* keep the screen on while fresh scenes arrive */
#define CN_FLAG_LANG_ID    2u /* the phone speaks Indonesian: the watch's own few words follow */

typedef struct { u32 magic, seq; u8 n_rects, n_lines, n_labels, flags; u16 n_pts; u8 vib_id, vib_seq; } CnHead;
typedef struct { i16 x, y, w, h; u16 color; u8 radius, pad; } CnRect;
typedef struct { u16 color; u8 width, n; } CnLine;
typedef struct { i16 x, y; } CnPoint; /* in the file; the watch widens them to LVGL's 32-bit points */
typedef struct { i16 x, y, w; u8 font, align; u16 color; char text[CN_TEXT]; } CnLabel;

#define CN_FILE_MAX (16 + 12 * CN_MAX_RECTS + 4 * CN_MAX_LINES + 4 * CN_MAX_PTS + 38 * CN_MAX_LABELS + 4)

typedef char cn_head_size[(sizeof(CnHead) == 16) ? 1 : -1];
typedef char cn_rect_size[(sizeof(CnRect) == 12) ? 1 : -1];
typedef char cn_line_size[(sizeof(CnLine) == 4) ? 1 : -1];
typedef char cn_label_size[(sizeof(CnLabel) == 38) ? 1 : -1];
#endif
