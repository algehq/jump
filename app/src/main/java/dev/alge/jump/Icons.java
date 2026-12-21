package dev.alge.jump;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;

/**
 * Outline icon set drawn on a 96x96 grid with a 5.8-unit round stroke (24dp icons at 1.45dp
 * stroke). Keeping the icons as code avoids hundreds of tiny vector files and lets every screen
 * tint them with the active palette.
 */
public final class Icons {
    private Icons() {
    }

    public static final int SEARCH = 1, SCAN = 2, GLOBE = 3, CLOSE = 4, PLUS = 5, MENU = 6, BACK = 7, FORWARD = 8,
            HOME = 9, DOTS = 10, SUN = 11, MOON = 12, STAR = 13, STAR_ADD = 14, STAR_FILL = 15, CLOCK = 16,
            DOWNLOAD = 17, INCOGNITO = 18, SHARE = 19, DESKTOP = 20, TOOLS = 21, SETTINGS = 22, FIND = 23,
            SAVE = 24, PAGE = 25, TRANSLATE = 26, CODE = 27, FULLSCREEN = 28, IMAGE = 29, RESOURCE = 30,
            UA = 31, NETLOG = 31 + 1, MARK_AD = 33, RELOAD = 34, QR = 35, SITECONF = 36, SCRIPTS = 37,
            SHIELD = 38, TEXT_SIZE = 39, ROTATE = 40, TRASH = 41, PRINT = 42, SPEAKER = 43, ADD_HOME = 44,
            CUSTOMIZE = 45, READER = 46, OPEN_WITH = 47, GAMEPAD = 48, AI = 49, FAVORITE = 50, REPORT = 51,
            WRENCH = 52, PALETTE = 53, SHIELD_CHECK = 54, SLIDERS = 55, INFO = 56, CHEVRON_DOWN = 57,
            CHEVRON_RIGHT = 58, CHECK = 59, COPY = 60, EDIT = 61, EXTERNAL = 62, FOLDER = 63, LOCK = 64,
            EYE = 65, EYE_OFF = 66, POWER = 67, TAB = 68, SYNC = 69, MIC = 70, CAMERA = 71, BELL = 72,
            DOWNLOAD_DONE = 73, ADD_FOLDER = 74, LIST = 75, PICTURE = 76, PLAY = 77, PAUSE = 78, STOP = 79,
            CLOCK_PLUS = 80, SHIELD_OFF = 81, HEART_FILL = 82, PLUS_CIRCLE = 83, MINUS_CIRCLE = 84,
            UP = 85, DOWN = 86, SORT = 87, LINK = 88, TEXT = 89, TUNE = 90, SEND = 91, SPEED = 92,
            HISTORY_CLEAR = 93, DOWNLOAD_ALL = 94, OPEN_TAB = 95, BOOKMARK_FOLDER = 96, COLOR_PLACEHOLDER = 97, ARROW_LEFT = 98;

    private static final int[][] STAR_PTS = buildStar();

    private static int[][] buildStar() {
        int[][] pts = new int[10][2];
        for (int i = 0; i < 10; i++) {
            double r = (i % 2 == 0) ? 36 : 16;
            double a = Math.toRadians(-90 + i * 36);
            pts[i][0] = (int) Math.round(48 + r * Math.cos(a));
            pts[i][1] = (int) Math.round(52 + r * Math.sin(a));
        }
        return pts;
    }

    public static Drawable get(Context c, int id, int color) {
        return get(c, id, color, 24);
    }

    public static Drawable get(Context c, int id, int color, float dpSize) {
        IconDrawable d = new IconDrawable(id, color);
        int px = Ui.dp(c, dpSize);
        d.setBounds(0, 0, px, px);
        return d;
    }

    public static Drawable get(Context c, int id, int color, int wPx, int hPx) {
        IconDrawable d = new IconDrawable(id, color);
        d.setBounds(0, 0, wPx, hPx);
        return d;
    }

    public static final class IconDrawable extends Drawable {
        private final int id;
        private int color;

        public IconDrawable(int id, int color) {
            this.id = id;
            this.color = color;
        }

        public void setColor(int color) {
            this.color = color;
            invalidateSelf();
        }

        public int iconColor() {
            return color;
        }

        @Override
        public int getIntrinsicWidth() {
            return getBounds().width();
        }

        @Override
        public int getIntrinsicHeight() {
            return getBounds().height();
        }

        @Override
        public void setAlpha(int alpha) {
            color = (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
            invalidateSelf();
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
        }

        @Override
        @SuppressWarnings("deprecation")
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            float s = Math.min(b.width(), b.height()) / 96f;
            float tx = b.left + (b.width() - 96 * s) / 2f;
            float ty = b.top + (b.height() - 96 * s) / 2f;
            canvas.save();
            canvas.translate(tx, ty);
            canvas.scale(s, s);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(color);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(5.8f);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            try {
                drawIcon(canvas, id, p);
            } catch (Exception ignored) {
            }
            canvas.restore();
        }
    }

    private static void line(Paint p, Canvas c, float x1, float y1, float x2, float y2) {
        c.drawLine(x1, y1, x2, y2, p);
    }

    private static void circle(Paint p, Canvas c, float cx, float cy, float r) {
        c.drawCircle(cx, cy, r, p);
    }

    private static void arc(Paint p, Canvas c, float l, float t, float r, float b, float start, float sweep) {
        c.drawArc(new RectF(l, t, r, b), start, sweep, false, p);
    }

    private static void rrect(Paint p, Canvas c, float l, float t, float r, float b, float rad) {
        c.drawRoundRect(new RectF(l, t, r, b), rad, rad, p);
    }

    private static void poly(Paint p, Canvas c, float... xy) {
        Path path = new Path();
        path.moveTo(xy[0], xy[1]);
        for (int i = 2; i < xy.length; i += 2) path.lineTo(xy[i], xy[i + 1]);
        c.drawPath(path, p);
    }

    private static void polyClosed(Paint p, Canvas c, float... xy) {
        Path path = new Path();
        path.moveTo(xy[0], xy[1]);
        for (int i = 2; i < xy.length; i += 2) path.lineTo(xy[i], xy[i + 1]);
        path.close();
        c.drawPath(path, p);
    }

    private static void starPath(Canvas c, Paint p, boolean fill) {
        Path path = new Path();
        path.moveTo(STAR_PTS[0][0], STAR_PTS[0][1]);
        for (int i = 1; i < 10; i++) path.lineTo(STAR_PTS[i][0], STAR_PTS[i][1]);
        path.close();
        if (fill) {
            Paint f = new Paint(p);
            f.setStyle(Paint.Style.FILL);
            c.drawPath(path, f);
        } else {
            c.drawPath(path, p);
        }
    }

    private static void shieldPath(Canvas c, Paint p) {
        Path path = new Path();
        path.moveTo(48, 12);
        path.lineTo(80, 24);
        path.lineTo(80, 48);
        path.cubicTo(80, 68, 66, 80, 48, 86);
        path.cubicTo(30, 80, 16, 68, 16, 48);
        path.lineTo(16, 24);
        path.close();
        c.drawPath(path, p);
    }

    private static void drawIcon(Canvas c, int id, Paint p) {
        switch (id) {
            case SEARCH:
                circle(p, c, 42, 42, 24);
                line(p, c, 60, 60, 82, 82);
                break;
            case SCAN:
                poly(p, c, 14, 34, 14, 16, 34, 16);
                poly(p, c, 62, 16, 82, 16, 82, 34);
                poly(p, c, 82, 62, 82, 80, 62, 80);
                poly(p, c, 34, 80, 14, 80, 14, 62);
                line(p, c, 28, 48, 68, 48);
                break;
            case GLOBE:
                circle(p, c, 48, 48, 36);
                arc(p, c, 30, 12, 66, 84, 0, 360);
                line(p, c, 12, 48, 84, 48);
                arc(p, c, 18, 22, 78, 74, 0, 360);
                break;
            case CLOSE:
                line(p, c, 24, 24, 72, 72);
                line(p, c, 72, 24, 24, 72);
                break;
            case PLUS:
                line(p, c, 48, 18, 48, 78);
                line(p, c, 18, 48, 78, 48);
                break;
            case MENU:
                line(p, c, 16, 20, 80, 20);
                line(p, c, 16, 48, 80, 48);
                line(p, c, 16, 76, 80, 76);
                break;
            case BACK:
                poly(p, c, 58, 18, 26, 48, 58, 78);
                break;
            case ARROW_LEFT:
                line(p, c, 78, 48, 18, 48);
                poly(p, c, 40, 24, 16, 48, 40, 72);
                break;
            case FORWARD:
                poly(p, c, 38, 18, 70, 48, 38, 78);
                break;
            case HOME:
                poly(p, c, 20, 44, 48, 18, 76, 44, 76, 78, 20, 78, 20, 44);
                break;
            case DOTS:
                circle(p, c, 24, 48, 5);
                circle(p, c, 48, 48, 5);
                circle(p, c, 72, 48, 5);
                break;
            case SUN:
                circle(p, c, 48, 48, 15);
                for (int i = 0; i < 8; i++) {
                    double a = Math.toRadians(i * 45);
                    line(p, c, (float) (48 + 24 * Math.cos(a)), (float) (48 + 24 * Math.sin(a)),
                            (float) (48 + 34 * Math.cos(a)), (float) (48 + 34 * Math.sin(a)));
                }
                break;
            case MOON:
                arc(p, c, 18, 14, 78, 82, 60, 270);
                arc(p, c, 36, 2, 102, 60, 120, 95);
                break;
            case STAR:
                starPath(c, p, false);
                break;
            case STAR_FILL:
                starPath(c, p, true);
                break;
            case STAR_ADD:
                starPath(c, p, false);
                line(p, c, 72, 62, 72, 84);
                line(p, c, 61, 73, 83, 73);
                break;
            case CLOCK:
                circle(p, c, 48, 48, 36);
                poly(p, c, 48, 26, 48, 50, 64, 62);
                break;
            case DOWNLOAD:
                line(p, c, 48, 14, 48, 62);
                poly(p, c, 28, 44, 48, 64, 68, 44);
                poly(p, c, 16, 76, 16, 82, 80, 82, 80, 76);
                break;
            case DOWNLOAD_DONE:
                line(p, c, 48, 14, 48, 56);
                poly(p, c, 28, 40, 48, 60, 68, 40);
                poly(p, c, 16, 78, 76, 78);
                poly(p, c, 54, 70, 62, 78, 80, 56);
                break;
            case INCOGNITO:
                poly(p, c, 22, 74, 22, 48);
                arc(p, c, 22, 22, 74, 74, 180, 180);
                poly(p, c, 74, 48, 74, 74, 64, 67, 54, 74, 44, 67, 34, 74, 22, 67);
                line(p, c, 36, 48, 36, 50);
                line(p, c, 60, 48, 60, 50);
                break;
            case SHARE:
                circle(p, c, 26, 48, 10);
                circle(p, c, 68, 24, 10);
                circle(p, c, 68, 72, 10);
                line(p, c, 35, 43, 59, 29);
                line(p, c, 35, 53, 59, 67);
                break;
            case DESKTOP:
                rrect(p, c, 12, 18, 84, 64, 8);
                line(p, c, 48, 64, 48, 80);
                line(p, c, 30, 80, 66, 80);
                break;
            case TOOLS:
                line(p, c, 14, 28, 82, 28);
                line(p, c, 14, 48, 82, 48);
                line(p, c, 14, 68, 82, 68);
                circle(p, c, 34, 28, 7);
                circle(p, c, 62, 48, 7);
                circle(p, c, 42, 68, 7);
                break;
            case SLIDERS:
                line(p, c, 14, 26, 82, 26);
                line(p, c, 14, 48, 82, 48);
                line(p, c, 14, 70, 82, 70);
                circle(p, c, 62, 26, 8);
                circle(p, c, 34, 48, 8);
                circle(p, c, 56, 70, 8);
                break;
            case SETTINGS:
                polyClosed(p, c, 48, 10, 80, 28, 80, 66, 48, 86, 16, 66, 16, 28);
                circle(p, c, 48, 48, 15);
                break;
            case FIND:
                circle(p, c, 42, 40, 22);
                line(p, c, 58, 58, 82, 82);
                line(p, c, 32, 34, 52, 34);
                line(p, c, 32, 44, 46, 44);
                break;
            case SAVE:
                poly(p, c, 26, 14, 70, 14, 70, 84, 48, 66, 26, 84, 26, 14);
                break;
            case PAGE:
                poly(p, c, 24, 12, 58, 12, 76, 30, 76, 84, 24, 84, 24, 12);
                poly(p, c, 58, 12, 58, 30, 76, 30);
                line(p, c, 36, 52, 62, 52);
                line(p, c, 36, 66, 54, 66);
                break;
            case TRANSLATE:
                rrect(p, c, 10, 14, 58, 54, 8);
                poly(p, c, 22, 40, 34, 24, 46, 40);
                line(p, c, 26, 34, 42, 34);
                rrect(p, c, 40, 42, 86, 82, 8);
                line(p, c, 60, 74, 60, 52);
                poly(p, c, 60, 52, 52, 62);
                poly(p, c, 60, 52, 68, 62);
                line(p, c, 52, 68, 68, 68);
                break;
            case CODE:
                poly(p, c, 34, 28, 14, 48, 34, 68);
                poly(p, c, 62, 28, 82, 48, 62, 68);
                line(p, c, 54, 20, 42, 76);
                break;
            case FULLSCREEN:
                poly(p, c, 14, 36, 14, 14, 36, 14);
                poly(p, c, 60, 14, 82, 14, 82, 36);
                poly(p, c, 82, 60, 82, 82, 60, 82);
                poly(p, c, 36, 82, 14, 82, 14, 60);
                break;
            case IMAGE:
                rrect(p, c, 12, 18, 84, 78, 8);
                circle(p, c, 32, 36, 6);
                poly(p, c, 16, 70, 38, 50, 54, 64, 66, 54, 80, 68);
                break;
            case RESOURCE:
                circle(p, c, 48, 48, 6);
                arc(p, c, 26, 26, 70, 70, 135, 90);
                arc(p, c, 26, 26, 70, 70, 315, 90);
                arc(p, c, 8, 8, 88, 88, 135, 90);
                arc(p, c, 8, 8, 88, 88, 315, 90);
                break;
            case UA:
                rrect(p, c, 26, 10, 70, 86, 10);
                line(p, c, 42, 74, 54, 74);
                break;
            case NETLOG:
                line(p, c, 16, 24, 80, 24);
                line(p, c, 16, 44, 66, 44);
                line(p, c, 16, 64, 74, 64);
                line(p, c, 20, 80, 20, 80);
                break;
            case MARK_AD:
                shieldPath(c, p);
                line(p, c, 34, 48, 62, 48);
                break;
            case RELOAD:
                arc(p, c, 16, 16, 80, 80, -60, 300);
                poly(p, c, 62, 16, 80, 22, 74, 40);
                break;
            case QR:
                rrect(p, c, 12, 12, 38, 38, 4);
                rrect(p, c, 58, 12, 84, 38, 4);
                rrect(p, c, 12, 58, 38, 84, 4);
                line(p, c, 58, 58, 58, 70);
                line(p, c, 70, 58, 70, 58);
                line(p, c, 82, 58, 82, 70);
                line(p, c, 58, 82, 70, 82);
                line(p, c, 82, 82, 82, 82);
                break;
            case SITECONF:
                circle(p, c, 48, 46, 34);
                arc(p, c, 30, 12, 66, 80, 0, 360);
                line(p, c, 14, 46, 82, 46);
                poly(p, c, 62, 70, 70, 80, 88, 64);
                break;
            case SCRIPTS:
                poly(p, c, 22, 12, 54, 12, 74, 32, 74, 86, 22, 86, 22, 12);
                poly(p, c, 34, 54, 26, 62, 34, 70);
                poly(p, c, 62, 54, 70, 62, 62, 70);
                line(p, c, 52, 50, 44, 74);
                break;
            case SHIELD:
                shieldPath(c, p);
                break;
            case SHIELD_CHECK:
                shieldPath(c, p);
                poly(p, c, 32, 48, 44, 60, 64, 38);
                break;
            case SHIELD_OFF:
                shieldPath(c, p);
                line(p, c, 24, 24, 72, 72);
                break;
            case TEXT_SIZE: {
                Paint f = new Paint(p);
                f.setStyle(Paint.Style.FILL);
                f.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                f.setTextAlign(Paint.Align.LEFT);
                f.setTextSize(34);
                c.drawText("A", 12, 70, f);
                f.setTextSize(50);
                c.drawText("A", 44, 76, f);
                break;
            }
            case ROTATE:
                rrect(p, c, 34, 16, 66, 68, 8);
                line(p, c, 44, 60, 56, 60);
                arc(p, c, 12, 32, 36, 56, 90, 180);
                poly(p, c, 14, 46, 12, 30, 28, 32);
                break;
            case TRASH:
                line(p, c, 18, 26, 78, 26);
                poly(p, c, 38, 26, 38, 14, 58, 14, 58, 26);
                poly(p, c, 26, 26, 30, 84, 66, 84, 70, 26);
                line(p, c, 42, 40, 44, 70);
                line(p, c, 54, 40, 52, 70);
                break;
            case PRINT:
                poly(p, c, 28, 34, 28, 14, 68, 14, 68, 34);
                rrect(p, c, 16, 34, 80, 66, 8);
                rrect(p, c, 28, 56, 68, 84, 4);
                line(p, c, 64, 46, 68, 46);
                break;
            case SPEAKER:
                poly(p, c, 14, 36, 32, 36, 54, 18, 54, 78, 32, 60, 14, 60, 14, 36);
                arc(p, c, 54, 26, 86, 70, -50, 100);
                arc(p, c, 54, 8, 108, 88, -50, 100);
                break;
            case ADD_HOME:
                rrect(p, c, 22, 12, 62, 84, 10);
                line(p, c, 36, 72, 48, 72);
                line(p, c, 72, 34, 72, 58);
                line(p, c, 60, 46, 84, 46);
                break;
            case CUSTOMIZE:
                rrect(p, c, 14, 14, 40, 40, 6);
                rrect(p, c, 56, 14, 82, 40, 6);
                rrect(p, c, 14, 56, 40, 82, 6);
                line(p, c, 58, 70, 74, 54);
                line(p, c, 74, 54, 82, 62);
                line(p, c, 66, 62, 82, 78);
                break;
            case READER:
                poly(p, c, 48, 24, 30, 16, 12, 18, 12, 78, 30, 76, 48, 84, 66, 76, 84, 78, 84, 18, 66, 16, 48, 24, 48, 84);
                break;
            case OPEN_WITH:
                rrect(p, c, 14, 34, 64, 82, 8);
                line(p, c, 48, 50, 82, 16);
                poly(p, c, 58, 16, 82, 16, 82, 40);
                break;
            case GAMEPAD:
                poly(p, c, 26, 30, 70, 30, 90, 66, 82, 78, 62, 64, 34, 64, 14, 78, 6, 66, 26, 30);
                line(p, c, 30, 46, 42, 46);
                line(p, c, 36, 40, 36, 52);
                circle(p, c, 62, 42, 4);
                circle(p, c, 72, 52, 4);
                break;
            case AI:
                poly(p, c, 22, 14, 70, 14, 82, 26, 82, 56, 70, 68, 46, 68, 28, 84, 28, 68, 22, 68, 10, 56, 10, 26);
                poly(p, c, 46, 26, 52, 40, 66, 46, 52, 52, 46, 66, 40, 52, 26, 46, 40, 40);
                break;
            case FAVORITE:
                pathHeart(c, p, false);
                break;
            case HEART_FILL:
                pathHeart(c, p, true);
                break;
            case REPORT:
                line(p, c, 24, 86, 24, 14);
                poly(p, c, 24, 16, 74, 16, 66, 30, 74, 44, 24, 44);
                break;
            case WRENCH:
                arc(p, c, 48, 8, 88, 48, -45, 180);
                arc(p, c, 62, 22, 88, 48, 60, 90);
                line(p, c, 54, 46, 16, 84);
                break;
            case PALETTE:
            case COLOR_PLACEHOLDER:
                arc(p, c, 12, 12, 84, 84, 30, 300);
                arc(p, c, 52, 52, 78, 78, 0, 300);
                circle(p, c, 34, 36, 5);
                circle(p, c, 54, 30, 5);
                circle(p, c, 68, 46, 5);
                break;
            case INFO:
                circle(p, c, 48, 48, 36);
                line(p, c, 48, 44, 48, 68);
                line(p, c, 48, 30, 48, 31);
                break;
            case CHEVRON_DOWN:
                poly(p, c, 22, 36, 48, 62, 74, 36);
                break;
            case CHEVRON_RIGHT:
                poly(p, c, 36, 22, 62, 48, 36, 74);
                break;
            case UP:
                poly(p, c, 22, 62, 48, 36, 74, 62);
                break;
            case DOWN:
                poly(p, c, 22, 36, 48, 62, 74, 36);
                break;
            case CHECK:
                poly(p, c, 18, 50, 40, 72, 78, 28);
                break;
            case COPY:
                rrect(p, c, 14, 28, 62, 84, 8);
                poly(p, c, 34, 28, 34, 12, 82, 12, 82, 68, 62, 68);
                break;
            case EDIT:
                poly(p, c, 62, 14, 82, 34, 34, 82, 14, 82, 14, 62, 62, 14);
                line(p, c, 52, 24, 72, 44);
                break;
            case EXTERNAL:
                rrect(p, c, 14, 14, 82, 82, 8);
                line(p, c, 40, 56, 68, 28);
                poly(p, c, 46, 28, 68, 28, 68, 50);
                break;
            case FOLDER:
                poly(p, c, 12, 26, 40, 26, 48, 36, 84, 36, 84, 78, 12, 78, 12, 26);
                line(p, c, 12, 44, 84, 44);
                break;
            case BOOKMARK_FOLDER:
                poly(p, c, 12, 26, 40, 26, 48, 36, 84, 36, 84, 78, 12, 78, 12, 26);
                break;
            case ADD_FOLDER:
                poly(p, c, 12, 26, 40, 26, 48, 36, 84, 36, 84, 78, 12, 78, 12, 26);
                line(p, c, 48, 50, 48, 68);
                line(p, c, 39, 59, 57, 59);
                break;
            case LOCK:
                rrect(p, c, 18, 42, 78, 84, 8);
                arc(p, c, 30, 12, 66, 60, 180, 180);
                line(p, c, 48, 56, 48, 70);
                break;
            case EYE:
                arc(p, c, 8, 24, 88, 72, 200, 140);
                arc(p, c, 8, 24, 88, 72, 20, 140);
                // simpler almond: two arcs above/below
                arc(p, c, 12, 6, 84, 90, 200, 140);
                arc(p, c, 12, 6, 84, 90, 20, 140);
                circle(p, c, 48, 48, 11);
                break;
            case EYE_OFF:
                arc(p, c, 12, 6, 84, 90, 200, 140);
                arc(p, c, 12, 6, 84, 90, 20, 140);
                line(p, c, 18, 18, 78, 78);
                break;
            case POWER:
                arc(p, c, 16, 16, 80, 82, -60, 300);
                line(p, c, 48, 12, 48, 48);
                break;
            case TAB:
                rrect(p, c, 16, 16, 80, 80, 14);
                break;
            case SYNC:
                arc(p, c, 16, 16, 80, 80, 200, 140);
                poly(p, c, 64, 16, 82, 28, 68, 44);
                arc(p, c, 16, 16, 80, 80, 20, 140);
                poly(p, c, 32, 80, 14, 68, 28, 52);
                break;
            case MIC:
                rrect(p, c, 36, 12, 60, 58, 12);
                arc(p, c, 22, 28, 74, 74, 0, 180);
                line(p, c, 48, 74, 48, 86);
                line(p, c, 34, 86, 62, 86);
                break;
            case CAMERA:
                poly(p, c, 12, 30, 32, 30, 38, 18, 58, 18, 64, 30, 84, 30, 84, 80, 12, 80, 12, 30);
                circle(p, c, 48, 54, 14);
                break;
            case BELL:
                arc(p, c, 22, 20, 74, 72, 180, 180);
                line(p, c, 22, 46, 18, 70);
                line(p, c, 74, 46, 78, 70);
                line(p, c, 16, 70, 80, 70);
                arc(p, c, 40, 70, 56, 86, 0, 180);
                break;
            case LIST:
                line(p, c, 16, 26, 80, 26);
                line(p, c, 16, 48, 80, 48);
                line(p, c, 16, 70, 80, 70);
                break;
            case PICTURE:
                rrect(p, c, 12, 18, 84, 78, 8);
                circle(p, c, 32, 36, 6);
                poly(p, c, 16, 70, 38, 50, 54, 64, 66, 54, 80, 68);
                break;
            case PLAY:
                polyClosed(p, c, 30, 16, 80, 48, 30, 80);
                break;
            case PAUSE:
                line(p, c, 34, 20, 34, 76);
                line(p, c, 62, 20, 62, 76);
                break;
            case STOP:
                rrect(p, c, 22, 22, 74, 74, 6);
                break;
            case CLOCK_PLUS:
                circle(p, c, 48, 44, 32);
                poly(p, c, 48, 26, 48, 46, 62, 56);
                line(p, c, 78, 66, 78, 86);
                line(p, c, 68, 76, 88, 76);
                break;
            case PLUS_CIRCLE:
                circle(p, c, 48, 48, 36);
                line(p, c, 48, 30, 48, 66);
                line(p, c, 30, 48, 66, 48);
                break;
            case MINUS_CIRCLE:
                circle(p, c, 48, 48, 36);
                line(p, c, 30, 48, 66, 48);
                break;
            case SORT:
                line(p, c, 18, 28, 56, 28);
                line(p, c, 18, 48, 46, 48);
                line(p, c, 18, 68, 36, 68);
                poly(p, c, 66, 20, 66, 76);
                poly(p, c, 54, 62, 66, 76, 78, 62);
                break;
            case LINK:
                arc(p, c, 8, 32, 52, 64, 0, 180);
                arc(p, c, 8, 32, 52, 64, 0, 360);
                arc(p, c, 44, 32, 88, 64, 0, 180);
                arc(p, c, 44, 32, 88, 64, 0, 360);
                line(p, c, 34, 48, 62, 48);
                break;
            case TEXT:
                line(p, c, 20, 22, 76, 22);
                line(p, c, 48, 22, 48, 78);
                break;
            case TUNE:
                line(p, c, 14, 28, 82, 28);
                line(p, c, 14, 48, 82, 48);
                line(p, c, 14, 68, 82, 68);
                circle(p, c, 36, 28, 8);
                circle(p, c, 60, 48, 8);
                circle(p, c, 40, 68, 8);
                break;
            case SEND:
                poly(p, c, 12, 48, 84, 16, 60, 84, 46, 56, 12, 48);
                line(p, c, 46, 56, 84, 16);
                break;
            case SPEED:
                arc(p, c, 12, 20, 84, 92, 180, 180);
                line(p, c, 48, 56, 70, 34);
                circle(p, c, 48, 56, 6);
                break;
            case HISTORY_CLEAR:
                circle(p, c, 48, 48, 34);
                line(p, c, 32, 32, 64, 64);
                line(p, c, 64, 32, 32, 64);
                break;
            case DOWNLOAD_ALL:
                line(p, c, 48, 14, 48, 58);
                poly(p, c, 28, 40, 48, 60, 68, 40);
                poly(p, c, 16, 72, 16, 82, 80, 82, 80, 72);
                line(p, c, 30, 66, 66, 66);
                break;
            case OPEN_TAB:
                rrect(p, c, 14, 20, 82, 80, 8);
                line(p, c, 14, 36, 82, 36);
                circle(p, c, 26, 28, 3);
                circle(p, c, 36, 28, 3);
                break;
            default:
                circle(p, c, 48, 48, 34);
                break;
        }
    }

    private static void pathHeart(Canvas c, Paint p, boolean fill) {
        Path path = new Path();
        path.moveTo(48, 82);
        path.cubicTo(20, 62, 10, 46, 10, 32);
        path.cubicTo(10, 18, 22, 10, 34, 10);
        path.cubicTo(42, 10, 48, 16, 48, 22);
        path.cubicTo(48, 16, 54, 10, 62, 10);
        path.cubicTo(74, 10, 86, 18, 86, 32);
        path.cubicTo(86, 46, 76, 62, 48, 82);
        path.close();
        if (fill) {
            Paint f = new Paint(p);
            f.setStyle(Paint.Style.FILL);
            c.drawPath(path, f);
        } else {
            c.drawPath(path, p);
        }
    }
}
