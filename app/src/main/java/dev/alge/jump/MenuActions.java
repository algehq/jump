package dev.alge.jump;

import android.content.Context;

/**
 * The 41 actions of the main menu (ids, icons, labels) recovered from the reference menu
 * definition table. Labels that depend on state (night mode, incognito, bookmark, desktop,
 * images) are resolved through {@link State}.
 */
public final class MenuActions {
    private MenuActions() {
    }

    public interface State {
        boolean night();

        boolean incognito();

        boolean desktop();

        boolean bookmarked();

        boolean favorite();

        boolean imagesBlocked();

        int blockedCount();
    }

    public static final class Item {
        public final int id;
        public final String label;
        public final int icon;
        public final boolean checked;

        Item(int id, String label, int icon, boolean checked) {
            this.id = id;
            this.label = label;
            this.icon = icon;
            this.checked = checked;
        }
    }

    public static Item item(Context c, int id, State s) {
        int icon = iconFor(id);
        boolean checked = false;
        String label;
        switch (id) {
            case 1:
                label = s.night() ? "Day mode" : "Night mode";
                icon = s.night() ? Icons.SUN : Icons.MOON;
                checked = s.night();
                break;
            case 2:
                label = "Bookmarks";
                break;
            case 3:
                label = "History";
                break;
            case 4:
                label = "Downloads";
                break;
            case 5:
                label = s.incognito() ? "Exit incognito" : "Incognito mode";
                checked = s.incognito();
                break;
            case 6:
                label = "Share";
                break;
            case 7:
                label = s.bookmarked() ? "Edit bookmark" : "Add bookmark";
                checked = s.bookmarked();
                break;
            case 8:
                label = s.desktop() ? "Mobile site" : "Desktop site";
                checked = s.desktop();
                break;
            case 9:
                label = "Tools";
                break;
            case 10:
                label = "Settings";
                break;
            case 11:
                label = "Find in page";
                break;
            case 12:
                label = "Save";
                break;
            case 13:
                label = "Saved pages";
                break;
            case 14:
                label = "Translate";
                break;
            case 15:
                label = "View source";
                break;
            case 16:
                label = "Full-screen";
                break;
            case 17:
                label = s.imagesBlocked() ? "Show images" : "Block images";
                checked = s.imagesBlocked();
                break;
            case 18:
                label = "Resource sniffer";
                break;
            case 19:
                label = "User-agent";
                break;
            case 20:
                label = "Network log";
                break;
            case 23:
                label = "Mark as ad";
                break;
            case 24:
                label = "Reload";
                break;
            case 25:
                label = "Scan QR code";
                break;
            case 26:
                label = "Site configuration";
                break;
            case 27:
                label = "Scripts";
                break;
            case 28:
                label = s.blockedCount() > 0 ? "Ad blocking (" + s.blockedCount() + ")" : "Ad blocking";
                checked = Prefs.get(c).adBlock();
                break;
            case 29:
                label = "Text size";
                break;
            case 30:
                label = "Orientation";
                break;
            case 31:
                label = "Clear data";
                break;
            case 32:
                label = "Print/PDF";
                break;
            case 33:
                label = "Read aloud";
                break;
            case 34:
                label = "Add to home screen";
                break;
            case 35:
                label = "Customize menu";
                break;
            case 36:
                label = "Reader mode";
                break;
            case 37:
                label = "Open with";
                break;
            case 38:
                label = "Game mode";
                break;
            case 39:
                label = "AI";
                break;
            case 40:
                label = s.favorite() ? "Edit favorite" : "Add favorite";
                checked = s.favorite();
                break;
            default:
                label = "";
                break;
        }
        return new Item(id, label, icon, checked);
    }

    public static int iconFor(int id) {
        switch (id) {
            case 1: return Icons.MOON;
            case 2: return Icons.STAR;
            case 3: return Icons.CLOCK;
            case 4: return Icons.DOWNLOAD;
            case 5: return Icons.INCOGNITO;
            case 6: return Icons.SHARE;
            case 7: return Icons.STAR_ADD;
            case 8: return Icons.DESKTOP;
            case 9: return Icons.TOOLS;
            case 10: return Icons.SETTINGS;
            case 11: return Icons.FIND;
            case 12: return Icons.SAVE;
            case 13: return Icons.PAGE;
            case 14: return Icons.TRANSLATE;
            case 15: return Icons.SOURCE;
            case 16: return Icons.FULLSCREEN;
            case 17: return Icons.IMAGE;
            case 18: return Icons.RESOURCE;
            case 19: return Icons.UA;
            case 20: return Icons.NETLOG;
            case 23: return Icons.MARK_AD;
            case 24: return Icons.RELOAD;
            case 25: return Icons.QR;
            case 26: return Icons.SITECONF;
            case 27: return Icons.SCRIPTS;
            case 28: return Icons.SHIELD;
            case 29: return Icons.TEXT_SIZE;
            case 30: return Icons.ROTATE;
            case 31: return Icons.TRASH;
            case 32: return Icons.PRINT;
            case 33: return Icons.SPEAKER;
            case 34: return Icons.ADD_HOME;
            case 35: return Icons.CUSTOMIZE;
            case 36: return Icons.READER;
            case 37: return Icons.OPEN_WITH;
            case 38: return Icons.GAMEPAD;
            case 39: return Icons.AI;
            case 40: return Icons.FAVORITE;
            default: return Icons.DOTS;
        }
    }

    /** Every menu action in the default display order (before user customisation). */
    public static final int[] ALL_IDS = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20,
            25, 34, 24, 33, 39, 30, 23, 27, 40, 26, 28, 29, 31, 32, 35, 36, 37, 38};

    public static boolean isAvailable(int id) {
        for (int available : ALL_IDS) if (available == id) return true;
        return false;
    }

    /** Context-menu actions (link / image / text long press). */
    public static final int CTX_OPEN = 1, CTX_OPEN_BG = 2, CTX_NEW_TAB = 3, CTX_COPY_LINK = 4, CTX_COPY_TEXT = 5,
            CTX_SHARE_LINK = 6, CTX_DOWNLOAD_LINK = 7, CTX_OPEN_IMAGE = 8, CTX_SAVE_IMAGE = 9, CTX_COPY_IMAGE = 10,
            CTX_SEARCH_IMAGE = 11, CTX_SHARE_IMAGE = 12, CTX_COPY_LINK_TEXT = 13, CTX_ADD_TO_HOMEPAGE = 14,
            CTX_SELECT_ALL = 15, CTX_SHARE_TEXT = 16, CTX_OPEN_INCOGNITO = 17, CTX_OPEN_APP = 18, CTX_BLOCK_AD = 19,
            CTX_COPY_URL = 20, CTX_OPEN_NEW_TAB = 21, CTX_SAVE_LINK = 22, CTX_HIDE_ELEMENT = 23, CTX_READ_FROM = 24,
            CTX_PREVIEW = 25, CTX_OPEN_IMAGE_TAB = 26, CTX_OPEN_IMAGE_BG = 27, CTX_SHARE_IMAGE_URL = 28,
            CTX_COPY_IMAGE_URL = 29;

    public static String ctxLabel(int id) {
        switch (id) {
            case CTX_OPEN: return "Open";
            case CTX_OPEN_BG: return "Open in background";
            case CTX_NEW_TAB: return "Open in new tab";
            case CTX_COPY_LINK: return "Copy link";
            case CTX_COPY_TEXT: return "Copy text";
            case CTX_SHARE_LINK: return "Share link";
            case CTX_DOWNLOAD_LINK: return "Download link";
            case CTX_OPEN_IMAGE: return "View image";
            case CTX_SAVE_IMAGE: return "Save image";
            case CTX_COPY_IMAGE: return "Copy image";
            case CTX_SEARCH_IMAGE: return "Search by image";
            case CTX_SHARE_IMAGE: return "Share image";
            case CTX_COPY_LINK_TEXT: return "Copy link text";
            case CTX_ADD_TO_HOMEPAGE: return "Add to homepage";
            case CTX_SELECT_ALL: return "Select all";
            case CTX_SHARE_TEXT: return "Share";
            case CTX_OPEN_INCOGNITO: return "Open in incognito";
            case CTX_OPEN_APP: return "Open with";
            case CTX_BLOCK_AD: return "Mark as ad";
            case CTX_COPY_URL: return "Copy link";
            case CTX_OPEN_NEW_TAB: return "Open in new tab";
            case CTX_SAVE_LINK: return "Save page";
            case CTX_HIDE_ELEMENT: return "Hide element";
            case CTX_READ_FROM: return "Read from here";
            case CTX_PREVIEW: return "Preview";
            case CTX_OPEN_IMAGE_TAB: return "Open image in new tab";
            case CTX_OPEN_IMAGE_BG: return "Open image in background";
            case CTX_SHARE_IMAGE_URL: return "Share image link";
            case CTX_COPY_IMAGE_URL: return "Copy image link";
            default: return "";
        }
    }

    public static int ctxIcon(int id) {
        switch (id) {
            case CTX_COPY_LINK:
            case CTX_COPY_TEXT:
            case CTX_COPY_IMAGE:
            case CTX_COPY_LINK_TEXT:
            case CTX_COPY_IMAGE_URL: return Icons.COPY;
            case CTX_SHARE_LINK:
            case CTX_SHARE_IMAGE:
            case CTX_SHARE_TEXT: return Icons.SHARE;
            case CTX_DOWNLOAD_LINK:
            case CTX_SAVE_IMAGE:
            case CTX_SAVE_LINK: return Icons.DOWNLOAD;
            case CTX_ADD_TO_HOMEPAGE: return Icons.FAVORITE;
            case CTX_OPEN_APP:
            case CTX_NEW_TAB:
            case CTX_OPEN_INCOGNITO:
            case CTX_OPEN_IMAGE:
            case CTX_OPEN_IMAGE_TAB: return Icons.OPEN_TAB;
            case CTX_OPEN_BG:
            case CTX_OPEN_IMAGE_BG: return Icons.PLUS_CIRCLE;
            case CTX_BLOCK_AD: return Icons.SHIELD;
            case CTX_HIDE_ELEMENT: return Icons.EYE_OFF;
            case CTX_FIND:
                return Icons.FIND;
            case CTX_READ_FROM: return Icons.SPEAKER;
            case CTX_SELECT_ALL: return Icons.CHECK;
            default: return Icons.EXTERNAL;
        }
    }

    private static final int CTX_FIND = 99;
}
