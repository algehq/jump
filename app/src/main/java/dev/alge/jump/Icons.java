package dev.alge.jump;

import android.content.Context;
import android.graphics.drawable.Drawable;

import java.util.Locale;

/**
 * Icon set. Every glyph is the original vector outline from the reference browser's
 * resources (96-unit grid, 5.923-unit round stroke), tinted with the active palette.
 */
public final class Icons {
    private Icons() {
    }

    public static final int SEARCH = 1, SCAN = 2, GLOBE = 3, CLOSE = 4, PLUS = 5, MENU = 6, BACK = 7, FORWARD = 8, HOME = 9, DOTS = 10, SUN = 11, MOON = 12, STAR = 13, STAR_FILL = 14, STAR_ADD = 15, CLOCK = 16, DOWNLOAD = 17, DOWNLOAD_DONE = 18, INCOGNITO = 19, SHARE = 20, DESKTOP = 21, TOOLS = 22, SLIDERS = 23, SETTINGS = 24, FIND = 25, SAVE = 26, PAGE = 27, TRANSLATE = 28, CODE = 29, SOURCE = 30, FULLSCREEN = 31, IMAGE = 32, RESOURCE = 33, UA = 34, NETLOG = 35, MARK_AD = 36, RELOAD = 37, QR = 38, SITECONF = 39, SCRIPTS = 40, SHIELD = 41, SHIELD_CHECK = 42, SHIELD_OFF = 43, TEXT_SIZE = 44, ROTATE = 45, TRASH = 46, PRINT = 47, SPEAKER = 48, ADD_HOME = 49, CUSTOMIZE = 50, READER = 51, OPEN_WITH = 52, GAMEPAD = 53, AI = 54, FAVORITE = 55, HEART_FILL = 56, REPORT = 57, WRENCH = 58, PALETTE = 59, COLOR_PLACEHOLDER = 60, INFO = 61, CHEVRON_DOWN = 62, CHEVRON_RIGHT = 63, UP = 64, DOWN = 65, CHECK = 66, COPY = 67, EDIT = 68, EXTERNAL = 69, FOLDER = 70, BOOKMARK_FOLDER = 71, ADD_FOLDER = 72, LOCK = 73, EYE = 74, EYE_OFF = 75, POWER = 76, TAB = 77, SYNC = 78, MIC = 79, CAMERA = 80, BELL = 81, LIST = 82, PICTURE = 83, PLAY = 84, PAUSE = 85, STOP = 86, CLOCK_PLUS = 87, PLUS_CIRCLE = 88, MINUS_CIRCLE = 89, SORT = 90, LINK = 91, TEXT = 92, TUNE = 93, SEND = 94, SPEED = 95, HISTORY_CLEAR = 96, DOWNLOAD_ALL = 97, OPEN_TAB = 98, ARROW_LEFT = 99, SEARCH_LIGHT = 100, EXPAND = 101, COLLAPSE = 102, FILL_URL = 103;

    /** Resolves a manifest icon name to a built-in icon id, or 0 when unknown. */
    public static int byName(String name) {
        if (name == null) return 0;
        switch (name.trim().toLowerCase(Locale.ROOT)) {
            case "search": return SEARCH;
            case "scan": return SCAN;
            case "globe": return GLOBE;
            case "close": return CLOSE;
            case "plus": return PLUS;
            case "menu": return MENU;
            case "back": return BACK;
            case "forward": return FORWARD;
            case "home": return HOME;
            case "dots": return DOTS;
            case "sun": return SUN;
            case "moon": return MOON;
            case "star": return STAR;
            case "clock": return CLOCK;
            case "download": return DOWNLOAD;
            case "incognito": return INCOGNITO;
            case "share": return SHARE;
            case "desktop": return DESKTOP;
            case "tools": return TOOLS;
            case "sliders": return SLIDERS;
            case "settings": return SETTINGS;
            case "find": return FIND;
            case "save": return SAVE;
            case "page": return PAGE;
            case "translate": return TRANSLATE;
            case "code": return CODE;
            case "scripts": return SCRIPTS;
            case "source": return SOURCE;
            case "image": return IMAGE;
            case "resource": return RESOURCE;
            case "netlog": return NETLOG;
            case "reload": return RELOAD;
            case "qr": return QR;
            case "shield": return SHIELD;
            case "text": return TEXT;
            case "trash": return TRASH;
            case "speaker": return SPEAKER;
            case "customize": return CUSTOMIZE;
            case "reader": return READER;
            case "gamepad": return GAMEPAD;
            case "ai": return AI;
            case "favorite": return FAVORITE;
            case "wrench": return WRENCH;
            case "palette": return PALETTE;
            case "info": return INFO;
            case "copy": return COPY;
            case "edit": return EDIT;
            case "external": return EXTERNAL;
            case "folder": return FOLDER;
            case "lock": return LOCK;
            case "eye": return EYE;
            case "eye_off": return EYE_OFF;
            case "power": return POWER;
            case "tab": return TAB;
            case "sync": return SYNC;
            case "mic": return MIC;
            case "camera": return CAMERA;
            case "bell": return BELL;
            case "list": return LIST;
            case "picture": return PICTURE;
            case "play": return PLAY;
            case "pause": return PAUSE;
            case "stop": return STOP;
            case "link": return LINK;
            case "send": return SEND;
            case "speed": return SPEED;
            case "open_tab": return OPEN_TAB;
            case "sort": return SORT;
            case "tune": return TUNE;
            default: return 0;
        }
    }

    public static Drawable get(Context c, int id, int color) {
        return tint(c, id, color);
    }

    public static Drawable get(Context c, int id, int color, float dpSize) {
        return tint(c, id, color);
    }

    public static Drawable get(Context c, int id, int color, int wPx, int hPx) {
        return tint(c, id, color);
    }

    private static Drawable tint(Context c, int id, int color) {
        Drawable d = c.getDrawable(res(id));
        if (d == null) return null;
        d = d.mutate();
        d.setTint(color);
        return d;
    }

    private static int res(int id) {
        switch (id) {
            case SEARCH: return R.drawable.ic_search;
            case SCAN: return R.drawable.ic_scan;
            case GLOBE: return R.drawable.ic_globe;
            case CLOSE: return R.drawable.ic_close;
            case PLUS: return R.drawable.ic_plus;
            case MENU: return R.drawable.ic_menu;
            case BACK: return R.drawable.ic_back;
            case FORWARD: return R.drawable.ic_forward;
            case HOME: return R.drawable.ic_home;
            case DOTS: return R.drawable.ic_dots;
            case SUN: return R.drawable.ic_sun;
            case MOON: return R.drawable.ic_moon;
            case STAR: return R.drawable.ic_star;
            case STAR_FILL: return R.drawable.ic_star_fill;
            case STAR_ADD: return R.drawable.ic_star_add;
            case CLOCK: return R.drawable.ic_clock;
            case DOWNLOAD: return R.drawable.ic_download;
            case DOWNLOAD_DONE: return R.drawable.ic_download_done;
            case INCOGNITO: return R.drawable.ic_incognito;
            case SHARE: return R.drawable.ic_share;
            case DESKTOP: return R.drawable.ic_desktop;
            case TOOLS: return R.drawable.ic_tools;
            case SLIDERS: return R.drawable.ic_sliders;
            case SETTINGS: return R.drawable.ic_settings;
            case FIND: return R.drawable.ic_find;
            case SAVE: return R.drawable.ic_save;
            case PAGE: return R.drawable.ic_page;
            case TRANSLATE: return R.drawable.ic_translate;
            case CODE: return R.drawable.ic_code;
            case SOURCE: return R.drawable.ic_source;
            case FULLSCREEN: return R.drawable.ic_fullscreen;
            case IMAGE: return R.drawable.ic_image;
            case RESOURCE: return R.drawable.ic_resource;
            case UA: return R.drawable.ic_ua;
            case NETLOG: return R.drawable.ic_netlog;
            case MARK_AD: return R.drawable.ic_mark_ad;
            case RELOAD: return R.drawable.ic_reload;
            case QR: return R.drawable.ic_qr;
            case SITECONF: return R.drawable.ic_siteconf;
            case SCRIPTS: return R.drawable.ic_scripts;
            case SHIELD: return R.drawable.ic_shield;
            case SHIELD_CHECK: return R.drawable.ic_shield_check;
            case SHIELD_OFF: return R.drawable.ic_shield_off;
            case TEXT_SIZE: return R.drawable.ic_text_size;
            case ROTATE: return R.drawable.ic_rotate;
            case TRASH: return R.drawable.ic_trash;
            case PRINT: return R.drawable.ic_print;
            case SPEAKER: return R.drawable.ic_speaker;
            case ADD_HOME: return R.drawable.ic_add_home;
            case CUSTOMIZE: return R.drawable.ic_customize;
            case READER: return R.drawable.ic_reader;
            case OPEN_WITH: return R.drawable.ic_open_with;
            case GAMEPAD: return R.drawable.ic_gamepad;
            case AI: return R.drawable.ic_ai;
            case FAVORITE: return R.drawable.ic_favorite;
            case HEART_FILL: return R.drawable.ic_heart_fill;
            case REPORT: return R.drawable.ic_report;
            case WRENCH: return R.drawable.ic_wrench;
            case PALETTE: return R.drawable.ic_palette;
            case COLOR_PLACEHOLDER: return R.drawable.ic_color_placeholder;
            case INFO: return R.drawable.ic_info;
            case CHEVRON_DOWN: return R.drawable.ic_chevron_down;
            case CHEVRON_RIGHT: return R.drawable.ic_chevron_right;
            case UP: return R.drawable.ic_up;
            case DOWN: return R.drawable.ic_down;
            case CHECK: return R.drawable.ic_check;
            case COPY: return R.drawable.ic_copy;
            case EDIT: return R.drawable.ic_edit;
            case EXTERNAL: return R.drawable.ic_external;
            case FOLDER: return R.drawable.ic_folder;
            case BOOKMARK_FOLDER: return R.drawable.ic_bookmark_folder;
            case ADD_FOLDER: return R.drawable.ic_add_folder;
            case LOCK: return R.drawable.ic_lock;
            case EYE: return R.drawable.ic_eye;
            case EYE_OFF: return R.drawable.ic_eye_off;
            case POWER: return R.drawable.ic_power;
            case TAB: return R.drawable.ic_tab;
            case SYNC: return R.drawable.ic_sync;
            case MIC: return R.drawable.ic_mic;
            case CAMERA: return R.drawable.ic_camera;
            case BELL: return R.drawable.ic_bell;
            case LIST: return R.drawable.ic_list;
            case PICTURE: return R.drawable.ic_picture;
            case PLAY: return R.drawable.ic_play;
            case PAUSE: return R.drawable.ic_pause;
            case STOP: return R.drawable.ic_stop;
            case CLOCK_PLUS: return R.drawable.ic_clock_plus;
            case PLUS_CIRCLE: return R.drawable.ic_plus_circle;
            case MINUS_CIRCLE: return R.drawable.ic_minus_circle;
            case SORT: return R.drawable.ic_sort;
            case LINK: return R.drawable.ic_link;
            case TEXT: return R.drawable.ic_text;
            case TUNE: return R.drawable.ic_tune;
            case SEND: return R.drawable.ic_send;
            case SPEED: return R.drawable.ic_speed;
            case HISTORY_CLEAR: return R.drawable.ic_history_clear;
            case DOWNLOAD_ALL: return R.drawable.ic_download_all;
            case OPEN_TAB: return R.drawable.ic_open_tab;
            case ARROW_LEFT: return R.drawable.ic_arrow_left;
            case SEARCH_LIGHT: return R.drawable.ic_search_light;
            case EXPAND: return R.drawable.ic_expand;
            case COLLAPSE: return R.drawable.ic_collapse;
            case FILL_URL: return R.drawable.ic_fill_url;
            default: return R.drawable.ic_dots;
        }
    }
}
