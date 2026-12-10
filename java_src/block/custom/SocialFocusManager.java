package block.custom;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Context;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;
import block.libraries.usage.appfeature.DetectionConfig;
import block.libraries.usage.appfeature.FeatureDetectionRule;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class SocialFocusManager {
    private static final String PKG_IG = "com.instagram.android";
    private static final String PKG_TT_1 = "com.ss.android.ugc.trill";
    private static final String PKG_TT_2 = "com.zhiliaoapp.musically";
    private static final String PKG_TT_3 = "com.tiktok.android";
    private static final String PKG_FB_1 = "com.facebook.katana";
    private static final String PKG_FB_2 = "com.facebook.lite";
    private static final String PKG_X = "com.twitter.android";
    private static final String PKG_THREADS = "com.instagram.barcelona";
    private static final String PKG_BLUESKY = "xyz.blueskyweb.app";
    private static final String PKG_REDDIT = "com.reddit.frontpage";
    private static final String PKG_YT_1 = "com.google.android.youtube";
    private static final String PKG_YT_2 = "app.revanced.android.youtube";

    public static final String FID_IG_REELS = "instagram_stories";
    public static final String FID_IG_SCROLL = "instagram_scroll";
    public static final String FID_TT_REELS = "tiktok_reels";
    public static final String FID_TT_SCROLL = "tiktok_scroll";
    public static final String FID_FB_REELS = "facebook_reels";
    public static final String FID_FB_SCROLL = "facebook_scroll";
    public static final String FID_X_REELS = "x_reels";
    public static final String FID_X_SCROLL = "x_scroll";
    public static final String FID_THREADS_REELS = "threads_reels";
    public static final String FID_BLUESKY_REELS = "bluesky_reels";
    public static final String FID_REDDIT_REELS = "reddit_reels";
    public static final String FID_YT_SHORTS = "youtube_shorts";
    public static final String FID_RV_SHORTS = "revanced_youtube_shorts";

    private static final int BG_PILL = UiThemeHelper.BG_PILL;
    private static final int TEXT_LIGHT = UiThemeHelper.TEXT_PRIMARY;
    private static final int STROKE_GRAY = UiThemeHelper.OUTLINE_GRAY;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static volatile Set<String> activeFeatureIds = Collections.emptySet();
    private static final Map<String, List<FeatureDetectionRule>> CUSTOM_RULES_BY_PKG = new HashMap<>();
    private static final Map<String, FeatureDetectionRule> CUSTOM_RULES_BY_ID = new HashMap<>();
    private static final Set<String> HANDLED_FEATURE_IDS = new HashSet<>();

    static {
        addCustomRule(FID_TT_REELS, PKG_TT_1, "Short videos & Home");
        addCustomRule(FID_TT_REELS, PKG_TT_2, "Short videos & Home");
        addCustomRule(FID_TT_REELS, PKG_TT_3, "Short videos & Home");

        addCustomRule(FID_FB_REELS, PKG_FB_1, "Reels");
        addCustomRule(FID_FB_REELS, PKG_FB_2, "Reels");

        addCustomRule(FID_X_REELS, PKG_X, "Short videos");
        addCustomRule(FID_THREADS_REELS, PKG_THREADS, "Short videos & Home");
        addCustomRule(FID_BLUESKY_REELS, PKG_BLUESKY, "Short videos & Home");
        addCustomRule(FID_REDDIT_REELS, PKG_REDDIT, "Short videos");

        HANDLED_FEATURE_IDS.add(FID_IG_REELS);
        HANDLED_FEATURE_IDS.add(FID_YT_SHORTS);
        HANDLED_FEATURE_IDS.add(FID_RV_SHORTS);
        HANDLED_FEATURE_IDS.add(FID_IG_SCROLL);
        HANDLED_FEATURE_IDS.add(FID_TT_SCROLL);
        HANDLED_FEATURE_IDS.add(FID_FB_SCROLL);
        HANDLED_FEATURE_IDS.add(FID_X_SCROLL);
    }

    private static void addCustomRule(String id, String pkg, String displayName) {
        FeatureDetectionRule rule = new FeatureDetectionRule(
            id,
            pkg,
            displayName,
            new DetectionConfig(Collections.<String>emptyList()),
            Collections.singletonList("global_action:navigate_back")
        );
        List<FeatureDetectionRule> list = CUSTOM_RULES_BY_PKG.get(pkg);
        if (list == null) {
            list = new ArrayList<>();
            CUSTOM_RULES_BY_PKG.put(pkg, list);
        }
        list.add(rule);
        if (!CUSTOM_RULES_BY_ID.containsKey(id)) {
            CUSTOM_RULES_BY_ID.put(id, rule);
        }
        HANDLED_FEATURE_IDS.add(id);
    }

    // Short-form tracking state (shared across short-form media)
    private static boolean wasInShortForm = false;
    private static int shortFormCount = 0;
    private static long lastEnteredItemMs = 0L;
    private static long lastShortFormExitedAtMs = 0L;
    private static long globalShortFormCooldownUntilMs = 0L;
    private static int consecutiveBackAttempts = 0;
    private static long lastBackActionMs = 0L;

    // Scroll tracking state
    private static long lastScanMs = 0L;
    private static long lastScrollBlockMs = 0L;
    private static final Map<String, Integer> lastScrollFromIndex = new HashMap<>();

    // Overlay pill
    private static WindowManager windowManager = null;
    private static TextView toastPillView = null;
    private static final Runnable HIDE_PILL_RUNNABLE = () -> removePillOverlay();

    private SocialFocusManager() {}

    public static boolean isHandledBySocialFocus(String featureId) {
        return featureId != null && HANDLED_FEATURE_IDS.contains(featureId);
    }

    public static FeatureDetectionRule findCustomRule(String featureId) {
        return featureId != null ? CUSTOM_RULES_BY_ID.get(featureId) : null;
    }

    public static List<FeatureDetectionRule> augmentPackageRules(String pkg, List<FeatureDetectionRule> existing) {
        List<FeatureDetectionRule> extras = CUSTOM_RULES_BY_PKG.get(pkg);
        if (extras == null || extras.isEmpty()) {
            return existing;
        }
        List<FeatureDetectionRule> merged = new ArrayList<>();
        Set<String> seenIds = new HashSet<>();
        if (existing != null) {
            for (FeatureDetectionRule r : existing) {
                if (r != null && r.getId() != null) {
                    merged.add(r);
                    seenIds.add(r.getId());
                }
            }
        }
        for (FeatureDetectionRule r : extras) {
            if (!seenIds.contains(r.getId())) {
                merged.add(r);
                seenIds.add(r.getId());
            }
        }
        return merged;
    }

    /**
     * Called from u88.i(List<vc0> newStatuses, ...) so SocialFocusManager only enforces
     * rules that are selected and currently active (enabled, unpaused, within schedule).
     */
    public static void updateActiveStatuses(List<?> statuses) {
        if (statuses == null || statuses.isEmpty()) {
            activeFeatureIds = Collections.emptySet();
            return;
        }
        Set<String> next = new HashSet<>();
        for (Object vc0Obj : statuses) {
            if (vc0Obj == null) continue;
            try {
                Object bk0Obj = vc0Obj.getClass().getMethod("a").invoke(vc0Obj);
                Object gg0Obj = vc0Obj.getClass().getMethod("b").invoke(vc0Obj);
                if (bk0Obj == null || gg0Obj == null) continue;

                boolean isActive = Boolean.TRUE.equals(gg0Obj.getClass().getMethod("d").invoke(gg0Obj));
                boolean isPaused = Boolean.TRUE.equals(gg0Obj.getClass().getMethod("f").invoke(gg0Obj));
                if (!isActive || isPaused) continue;

                Object nd0Obj = bk0Obj.getClass().getMethod("c").invoke(bk0Obj);
                if (nd0Obj == null) continue;
                Object featuresObj = nd0Obj.getClass().getMethod("e").invoke(nd0Obj);
                if (featuresObj instanceof List<?>) {
                    for (Object ck0Obj : (List<?>) featuresObj) {
                        if (ck0Obj == null) continue;
                        Object fid = ck0Obj.getClass().getMethod("a").invoke(ck0Obj);
                        if (fid instanceof String) {
                            next.add((String) fid);
                        }
                    }
                }
            } catch (Exception ignored) {}
        }
        activeFeatureIds = next;
    }

    private static boolean isFeatureActive(String featureId) {
        return activeFeatureIds.contains(featureId);
    }

    private static String shortFormFeatureForPkg(String pkg) {
        if (PKG_IG.equals(pkg)) return FID_IG_REELS;
        if (PKG_TT_1.equals(pkg) || PKG_TT_2.equals(pkg) || PKG_TT_3.equals(pkg)) return FID_TT_REELS;
        if (PKG_FB_1.equals(pkg) || PKG_FB_2.equals(pkg)) return FID_FB_REELS;
        if (PKG_X.equals(pkg)) return FID_X_REELS;
        if (PKG_THREADS.equals(pkg)) return FID_THREADS_REELS;
        if (PKG_BLUESKY.equals(pkg)) return FID_BLUESKY_REELS;
        if (PKG_REDDIT.equals(pkg)) return FID_REDDIT_REELS;
        if (PKG_YT_1.equals(pkg)) return FID_YT_SHORTS;
        if (PKG_YT_2.equals(pkg)) return FID_RV_SHORTS;
        return null;
    }

    private static String scrollFeatureForPkg(String pkg) {
        if (PKG_IG.equals(pkg)) return FID_IG_SCROLL;
        if (PKG_TT_1.equals(pkg) || PKG_TT_2.equals(pkg) || PKG_TT_3.equals(pkg)) return FID_TT_SCROLL;
        if (PKG_FB_1.equals(pkg) || PKG_FB_2.equals(pkg)) return FID_FB_SCROLL;
        if (PKG_X.equals(pkg)) return FID_X_SCROLL;
        return null;
    }

    public static void onServiceDisconnected() {
        MAIN.post(() -> removePillOverlay());
    }

    public static void onEvent(AccessibilityService service, AccessibilityEvent event) {
        if (service == null || event == null) return;
        CharSequence pkgCs = event.getPackageName();
        if (pkgCs == null) return;
        String pkg = pkgCs.toString();

        String shortFid = shortFormFeatureForPkg(pkg);
        String scrollFid = scrollFeatureForPkg(pkg);
        boolean shortActive = shortFid != null && isFeatureActive(shortFid);
        boolean scrollActive = scrollFid != null && isFeatureActive(scrollFid);

        if (!shortActive && !scrollActive) {
            if (wasInShortForm) {
                wasInShortForm = false;
                lastShortFormExitedAtMs = SystemClock.uptimeMillis();
            }
            return;
        }

        int eventType = event.getEventType();
        if (eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            && eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
            && eventType != AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            return;
        }

        long now = SystemClock.uptimeMillis();
        boolean isScrollEvent = (eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED);
        if (!isScrollEvent && eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED && now - lastScanMs < 300L) {
            return;
        }
        lastScanMs = now;

        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        if (root == null) return;

        try {
            if (isTikTok(pkg)) {
                if (shortActive || scrollActive) {
                    handleTikTokHomeToProfile(service, root);
                }
                return;
            }
            if (PKG_THREADS.equals(pkg)) {
                if (shortActive || scrollActive) {
                    handleThreadsToProfile(service, root);
                }
                return;
            }
            if (PKG_BLUESKY.equals(pkg)) {
                if (shortActive || scrollActive) {
                    handleBlueskyToProfile(service, root);
                }
                return;
            }
            if (PKG_REDDIT.equals(pkg)) {
                if (shortActive || scrollActive) {
                    handleRedditFullscreenVideo(service, root, event);
                }
                return;
            }
            if (isFacebook(pkg) && (shortActive || scrollActive)) {
                if (handleFacebookHomeToProfile(service, root)) {
                    return;
                }
            }
            if (PKG_IG.equals(pkg)) {
                if ((shortActive || scrollActive) && isNodeSelectedByViewId(root, "com.instagram.android:id/clips_tab")) {
                    if (now - lastBackActionMs >= 650L
                        && clickViewById(service, root, "com.instagram.android:id/direct_tab")) {
                        lastBackActionMs = now;
                        showStatusPill(service, "Brainrot Blocked");
                    }
                    return;
                }
            }

            if (shortActive || scrollActive) {
                boolean scrolledDown = isScrollEvent && isDownwardScroll(pkg, event);
                handleShortForm(service, pkg, root, event, isScrollEvent);
                if (scrolledDown && isInShortFormNow(pkg, root) && !isInMessagesScreen(pkg, root)) {
                    handleScrollBlock(service);
                }
            } else if (wasInShortForm) {
                wasInShortForm = false;
                lastShortFormExitedAtMs = now;
            }
        } finally {
            try { root.recycle(); } catch (Exception ignored) {}
        }
    }

    private static void handleShortForm(
        AccessibilityService service,
        String pkg,
        AccessibilityNodeInfo root,
        AccessibilityEvent event,
        boolean isScrollEvent
    ) {
        long nowWall = System.currentTimeMillis();
        long nowUp = SystemClock.uptimeMillis();
        boolean inShortForm = isInShortFormNow(pkg, root);

        if (!inShortForm) {
            if (wasInShortForm) {
                wasInShortForm = false;
                lastShortFormExitedAtMs = nowUp;
                consecutiveBackAttempts = 0;
            }
            return;
        }

        // Currently inside short-form player
        if (nowWall < globalShortFormCooldownUntilMs) {
            showStatusPill(service, "Brainrot Blocked");
            redirectOutOfShortForm(service, pkg, root);
            return;
        }

        int maxPlays = PauseConfigManager.getReelsMaxPlays(service);
        int cooldownSec = PauseConfigManager.getReelsCooldownSeconds(service);

        if (!wasInShortForm) {
            wasInShortForm = true;
            consecutiveBackAttempts = 0;
            lastScrollFromIndex.remove(pkg);
            if (shortFormCount == 0 || (nowUp - lastShortFormExitedAtMs > 15_000L)) {
                shortFormCount = 1;
            } else if (nowUp - lastShortFormExitedAtMs >= 3_000L) {
                shortFormCount++;
            }
            lastEnteredItemMs = nowUp;
            if (shortFormCount <= maxPlays) {
                showStatusPill(service, "Brainrot Allowance (" + shortFormCount + "/" + maxPlays + ")");
            }
        } else if (isScrollEvent && (nowUp - lastEnteredItemMs >= 1200L) && isVerticalNextScroll(pkg, event)) {
            shortFormCount++;
            lastEnteredItemMs = nowUp;
            if (shortFormCount <= maxPlays) {
                showStatusPill(service, "Brainrot Allowance (" + shortFormCount + "/" + maxPlays + ")");
            }
        }

        if (shortFormCount > maxPlays) {
            globalShortFormCooldownUntilMs = nowWall + (cooldownSec * 1000L);
            shortFormCount = 0;
            showStatusPill(service, "Brainrotted, pause a minute.");
            redirectOutOfShortForm(service, pkg, root);
        }
    }

    private static void redirectOutOfShortForm(AccessibilityService service, String pkg, AccessibilityNodeInfo root) {
        long now = SystemClock.uptimeMillis();
        if (now - lastBackActionMs < 700L) return;
        lastBackActionMs = now;
        consecutiveBackAttempts++;

        if (isTikTok(pkg) && consecutiveBackAttempts >= 2) {
            // TikTok opens directly on For You root feed where Back may exit or stay; fallback to Inbox
            if (clickNodeByDescOrText(root, new String[]{"Inbox", "Messages"})) {
                consecutiveBackAttempts = 0;
                return;
            }
        }
        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK);
    }

    private static void handleScrollBlock(AccessibilityService service) {
        long now = SystemClock.uptimeMillis();
        if (now - lastScrollBlockMs < 750L) return;
        lastScrollBlockMs = now;

        showStatusPill(service, "Brainrot Blocked");
        performReverseScrollGesture(service);
    }

    private static final Map<String, Integer> lastDownScrollFromIndex = new HashMap<>();

    private static boolean isDownwardScroll(String pkg, AccessibilityEvent event) {
        if (Build.VERSION.SDK_INT >= 28) {
            int dy = event.getScrollDeltaY();
            if (dy > 30) return true;
            if (dy < -30) return false;
        }
        int from = event.getFromIndex();
        if (from >= 0) {
            Integer prev = lastDownScrollFromIndex.get(pkg);
            lastDownScrollFromIndex.put(pkg, from);
            if (prev == null) return from > 0;
            return from > prev;
        }
        return false;
    }

    private static boolean isVerticalNextScroll(String pkg, AccessibilityEvent event) {
        if (Build.VERSION.SDK_INT >= 28) {
            int dy = event.getScrollDeltaY();
            if (dy > 30) return true;
        }
        int from = event.getFromIndex();
        if (from >= 0) {
            Integer prev = lastScrollFromIndex.get(pkg);
            lastScrollFromIndex.put(pkg, from);
            if (prev == null) return from > 0;
            return from > prev;
        }
        return false;
    }

    private static void performReverseScrollGesture(AccessibilityService service) {
        if (Build.VERSION.SDK_INT < 24) return;
        DisplayMetrics dm = service.getResources().getDisplayMetrics();
        float x = dm.widthPixels * 0.5f;
        float startY = dm.heightPixels * 0.38f;
        float endY = dm.heightPixels * 0.68f;
        Path path = new Path();
        path.moveTo(x, startY);
        path.lineTo(x, endY);
        GestureDescription.Builder builder = new GestureDescription.Builder();
        builder.addStroke(new GestureDescription.StrokeDescription(path, 0L, 140L));
        service.dispatchGesture(builder.build(), null, null);
    }

    private static boolean isInShortFormNow(String pkg, AccessibilityNodeInfo root) {
        if (PKG_IG.equals(pkg)) {
            return hasVisibleViewId(root, "com.instagram.android:id/clips_viewer_view_pager")
                || isNodeSelectedByViewId(root, "com.instagram.android:id/clips_tab");
        }
        if (PKG_YT_1.equals(pkg) || PKG_YT_2.equals(pkg)) {
            return hasVisibleViewId(root, pkg + ":id/reel_watch_fragment_root")
                || hasVisibleViewId(root, pkg + ":id/reel_recycler");
        }
        if (isFacebook(pkg)) {
            return isFacebookReelsSelected(root) || hasFacebookReelsControls(root);
        }
        if (isTikTok(pkg)) {
            // TikTok Home video feed (For You / Following / Friends) — NOT Inbox / Profile / Search results
            if (isTikTokNonVideoTab(root)) return false;
            return hasTikTokVideoControls(root);
        }
        if (PKG_X.equals(pkg)) {
            return hasXImmersiveVideo(root);
        }
        return false;
    }

    private static boolean isInMessagesScreen(String pkg, AccessibilityNodeInfo root) {
        if (PKG_IG.equals(pkg)) {
            return isNodeSelectedByViewId(root, "com.instagram.android:id/direct_tab")
                || hasVisibleViewId(root, "com.instagram.android:id/thread_list")
                || hasVisibleViewId(root, "com.instagram.android:id/direct_inbox_null_state");
        }
        if (isTikTok(pkg)) {
            return isDescSelected(root, new String[]{"Inbox", "Messages"});
        }
        if (PKG_X.equals(pkg)) {
            return isDescSelected(root, new String[]{"Messages"})
                || hasDescPrefix(root, new String[]{"Close navigation menu"});
        }
        if (isFacebook(pkg)) {
            return hasDescContains(root, new String[]{"Chats", "Messenger"});
        }
        return false;
    }

    private static boolean isTikTokNonVideoTab(AccessibilityNodeInfo root) {
        return isDescSelected(root, new String[]{"Inbox", "Profile", "Shop", "Friends"})
            || hasVisibleText(root, new String[]{"Edit profile", "Share profile"});
    }

    private static boolean hasTikTokVideoControls(AccessibilityNodeInfo root) {
        boolean hasForYou = hasVisibleTextOrDesc(root, new String[]{"For You", "Following"});
        boolean hasVideoAction = hasDescContains(root, new String[]{"Like video", "Comment", "Share video", "Add to Favorites"});
        return hasForYou || hasVideoAction;
    }

    private static boolean isFacebookReelsSelected(AccessibilityNodeInfo root) {
        List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByText("Reels");
        if (nodes == null) return false;
        for (AccessibilityNodeInfo n : nodes) {
            if (n != null && n.isVisibleToUser() && n.isSelected()) {
                CharSequence d = n.getContentDescription();
                if (d != null && d.toString().startsWith("Reels")) return true;
            }
        }
        return false;
    }

    private static boolean hasFacebookReelsControls(AccessibilityNodeInfo root) {
        return hasDescContains(root, new String[]{"Reels player", "Like this reel", "Comment on this reel", "Share this reel"});
    }

    private static boolean handleFacebookHomeToProfile(AccessibilityService service, AccessibilityNodeInfo root) {
        if (!isFacebookTabSelectedPrefix(root, "Home, tab")) {
            return false;
        }
        long now = SystemClock.uptimeMillis();
        if (now - lastBackActionMs < 650L) return true;
        if (clickFacebookTabByPrefix(service, root, "Profile, tab")
            || clickFacebookTabByPrefix(service, root, "Menu, tab")) {
            lastBackActionMs = now;
            showStatusPill(service, "Brainrot Blocked");
            return true;
        }
        return false;
    }

    private static boolean isFacebookTabSelectedPrefix(AccessibilityNodeInfo root, String prefix) {
        AccessibilityNodeInfo node = findNodeByDescPrefix(root, prefix, 0);
        if (node == null) return false;
        boolean sel = node.isSelected();
        try { node.recycle(); } catch (Exception ignored) {}
        return sel;
    }

    private static boolean clickFacebookTabByPrefix(AccessibilityService service, AccessibilityNodeInfo root, String prefix) {
        AccessibilityNodeInfo node = findNodeByDescPrefix(root, prefix, 0);
        if (node == null) return false;
        boolean ok = performClickOrTap(service, node);
        try { node.recycle(); } catch (Exception ignored) {}
        return ok;
    }

    private static AccessibilityNodeInfo findNodeByDescPrefix(AccessibilityNodeInfo node, String prefix, int depth) {
        if (node == null || depth > 14) return null;
        if (node.isVisibleToUser()) {
            CharSequence d = node.getContentDescription();
            if (d != null && d.toString().startsWith(prefix)) {
                return AccessibilityNodeInfo.obtain(node);
            }
        }
        int c = node.getChildCount();
        for (int i = 0; i < c; i++) {
            AccessibilityNodeInfo ch = node.getChild(i);
            if (ch != null) {
                AccessibilityNodeInfo hit = findNodeByDescPrefix(ch, prefix, depth + 1);
                try { ch.recycle(); } catch (Exception ignored) {}
                if (hit != null) return hit;
            }
        }
        return null;
    }

    private static void handleRedditFullscreenVideo(AccessibilityService service, AccessibilityNodeInfo root, AccessibilityEvent event) {
        boolean hasBottomNav = hasVisibleTextOrDesc(root, new String[]{"Home", "Communities", "Chat", "Inbox"});
        if (hasBottomNav) return;

        CharSequence clsCs = event != null ? event.getClassName() : null;
        String cls = clsCs != null ? clsCs.toString() : "";
        boolean isVideoActivity = cls.contains("VideoPlayer") || cls.contains("TheaterMode") || cls.contains("Watch");
        boolean hasVideoView = hasVisibleViewId(root, "com.reddit.frontpage:id/video_player_view")
            || hasVisibleViewId(root, "com.reddit.frontpage:id/exo_subtitles")
            || hasVisibleViewId(root, "com.reddit.frontpage:id/watch_feed_recycler");
        boolean hasVideoControls = hasVisibleTextOrDesc(root, new String[]{"Mute", "Unmute", "Pause", "Play", "Replay"})
            && hasVisibleTextOrDesc(root, new String[]{"Upvote", "Comment", "Share"});

        if (!isVideoActivity && !hasVideoView && !hasVideoControls) {
            return;
        }

        long now = SystemClock.uptimeMillis();
        if (now - lastBackActionMs < 1100L) return;
        lastBackActionMs = now;
        showStatusPill(service, "Brainrot Blocked");
        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK);
    }

    private static boolean hasXImmersiveVideo(AccessibilityNodeInfo root) {
        if (hasVisibleViewId(root, "com.twitter.android:id/immersive_video_player")) {
            return true;
        }
        boolean hasMainChrome = hasVisibleTextOrDesc(root, new String[]{
            "Show navigation drawer", "Close navigation menu", "Explore", "Messages", "Search X"
        });
        if (hasMainChrome) {
            return false;
        }
        if (hasVisibleViewId(root, "com.twitter.android:id/video_player_view")) {
            return true;
        }
        return hasVisibleTextOrDesc(root, new String[]{"Pause", "Play", "Mute", "Unmute", "Replay"})
            || (hasVisibleTextOrDesc(root, new String[]{"Repost", "Bookmark", "Like"})
                && !hasVisibleTextOrDesc(root, new String[]{"Post", "Replies", "Edit profile", "For you", "Following"}));
    }

    private static void handleTikTokHomeToProfile(AccessibilityService service, AccessibilityNodeInfo root) {
        if (isTikTokNonVideoTab(root)) return;
        boolean onHome = isDescSelected(root, new String[]{"Home"})
            || hasVisibleTextOrDesc(root, new String[]{"For You", "Following"});
        if (!onHome) return;

        long now = SystemClock.uptimeMillis();
        if (now - lastBackActionMs < 650L) return;
        if (clickExactNodeByDescOrText(service, root, "Profile")) {
            lastBackActionMs = now;
            showStatusPill(service, "Brainrot Blocked");
        }
    }

    private static void handleThreadsToProfile(AccessibilityService service, AccessibilityNodeInfo root) {
        if (hasVisibleTextOrDesc(root, new String[]{"Edit profile", "Share profile"})) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (now - lastBackActionMs < 750L) return;

        boolean hasBottomNav = hasVisibleTextOrDesc(root, new String[]{"Feed"})
            && hasVisibleTextOrDesc(root, new String[]{"Profile"});
        boolean onFeed = hasBottomNav && hasVisibleViewId(root, "feed_post_ufi_like_button");

        if (onFeed) {
            if (clickExactNodeByDescOrText(service, root, "Profile")) {
                lastBackActionMs = now;
                showStatusPill(service, "Brainrot Blocked");
            }
            return;
        }

        if (!hasBottomNav
            && hasVisibleTextOrDesc(root, new String[]{"Mute", "Unmute", "Pause", "Play"})
            && (now - lastBackActionMs >= 1400L)) {
            lastBackActionMs = now;
            showStatusPill(service, "Brainrot Blocked");
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK);
        }
    }

    private static void handleBlueskyToProfile(AccessibilityService service, AccessibilityNodeInfo root) {
        if (hasVisibleTextOrDesc(root, new String[]{"Edit Profile", "Edit profile"})) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (now - lastBackActionMs < 750L) return;

        boolean onHome = hasVisibleViewId(root, "viewHeaderHomeFeedPrefsBtn")
            || hasVisibleViewId(root, "xyz.blueskyweb.app:id/viewHeaderHomeFeedPrefsBtn")
            || hasVisibleViewId(root, "homeScreenFeedTabs-selector-0")
            || hasVisibleViewId(root, "xyz.blueskyweb.app:id/homeScreenFeedTabs-selector-0")
            || hasVisibleViewId(root, "homeScreenFeedTabs-selector-1")
            || hasVisibleViewId(root, "xyz.blueskyweb.app:id/homeScreenFeedTabs-selector-1");

        if (onHome) {
            if (clickViewById(service, root, "bottomBarProfileBtn")
                || clickViewById(service, root, "xyz.blueskyweb.app:id/bottomBarProfileBtn")
                || clickExactNodeByDescOrText(service, root, "Profile")) {
                lastBackActionMs = now;
                showStatusPill(service, "Brainrot Blocked");
            }
            return;
        }

        boolean hasBottomBar = hasVisibleViewId(root, "bottomBarProfileBtn")
            || hasVisibleViewId(root, "xyz.blueskyweb.app:id/bottomBarProfileBtn")
            || hasVisibleTextOrDesc(root, new String[]{"Profile"});
        if (!hasBottomBar
            && hasVisibleTextOrDesc(root, new String[]{"Mute", "Unmute", "Pause", "Play"})
            && (now - lastBackActionMs >= 1400L)) {
            lastBackActionMs = now;
            showStatusPill(service, "Brainrot Blocked");
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK);
        }
    }

    private static boolean isTikTok(String pkg) {
        return PKG_TT_1.equals(pkg) || PKG_TT_2.equals(pkg) || PKG_TT_3.equals(pkg);
    }

    private static boolean isFacebook(String pkg) {
        return PKG_FB_1.equals(pkg) || PKG_FB_2.equals(pkg);
    }

    private static boolean hasVisibleViewId(AccessibilityNodeInfo root, String viewId) {
        List<AccessibilityNodeInfo> list = root.findAccessibilityNodeInfosByViewId(viewId);
        if (list == null) return false;
        for (AccessibilityNodeInfo n : list) {
            if (n != null && n.isVisibleToUser()) return true;
        }
        return false;
    }

    private static boolean isNodeSelectedByViewId(AccessibilityNodeInfo root, String viewId) {
        List<AccessibilityNodeInfo> list = root.findAccessibilityNodeInfosByViewId(viewId);
        if (list == null) return false;
        for (AccessibilityNodeInfo n : list) {
            if (n != null && n.isVisibleToUser() && n.isSelected()) return true;
        }
        return false;
    }

    private static boolean isDescSelected(AccessibilityNodeInfo root, String[] labels) {
        for (String label : labels) {
            List<AccessibilityNodeInfo> list = root.findAccessibilityNodeInfosByText(label);
            if (list == null) continue;
            for (AccessibilityNodeInfo n : list) {
                if (n != null && n.isVisibleToUser() && n.isSelected()) return true;
            }
        }
        return false;
    }

    private static boolean hasVisibleText(AccessibilityNodeInfo root, String[] labels) {
        for (String label : labels) {
            List<AccessibilityNodeInfo> list = root.findAccessibilityNodeInfosByText(label);
            if (list == null) continue;
            for (AccessibilityNodeInfo n : list) {
                if (n != null && n.isVisibleToUser()) return true;
            }
        }
        return false;
    }

    private static boolean hasVisibleTextOrDesc(AccessibilityNodeInfo root, String[] labels) {
        return hasVisibleText(root, labels) || hasDescContains(root, labels);
    }

    private static boolean hasDescPrefix(AccessibilityNodeInfo root, String[] prefixes) {
        return scanDesc(root, prefixes, true, 0);
    }

    private static boolean hasDescContains(AccessibilityNodeInfo root, String[] needles) {
        return scanDesc(root, needles, false, 0);
    }

    private static boolean scanDesc(AccessibilityNodeInfo node, String[] targets, boolean prefixOnly, int depth) {
        if (node == null || depth > 16) return false;
        if (node.isVisibleToUser()) {
            CharSequence d = node.getContentDescription();
            if (d != null) {
                String s = d.toString();
                for (String t : targets) {
                    if (prefixOnly ? s.startsWith(t) : s.contains(t)) {
                        return true;
                    }
                }
            }
        }
        int c = node.getChildCount();
        for (int i = 0; i < c; i++) {
            AccessibilityNodeInfo ch = node.getChild(i);
            if (ch != null) {
                boolean hit = scanDesc(ch, targets, prefixOnly, depth + 1);
                try { ch.recycle(); } catch (Exception ignored) {}
                if (hit) return true;
            }
        }
        return false;
    }

    private static boolean clickViewById(AccessibilityService service, AccessibilityNodeInfo root, String viewId) {
        List<AccessibilityNodeInfo> list = root.findAccessibilityNodeInfosByViewId(viewId);
        if (list == null) return false;
        for (AccessibilityNodeInfo n : list) {
            if (n == null || !n.isVisibleToUser()) continue;
            if (performClickOrTap(service, n)) return true;
        }
        return false;
    }

    private static boolean clickExactNodeByDescOrText(AccessibilityService service, AccessibilityNodeInfo root, String exactLabel) {
        List<AccessibilityNodeInfo> list = root.findAccessibilityNodeInfosByText(exactLabel);
        if (list != null) {
            for (AccessibilityNodeInfo n : list) {
                if (n == null || !n.isVisibleToUser()) continue;
                CharSequence t = n.getText();
                CharSequence d = n.getContentDescription();
                boolean match = (t != null && exactLabel.equalsIgnoreCase(t.toString().trim()))
                    || (d != null && exactLabel.equalsIgnoreCase(d.toString().trim()));
                if (!match) continue;
                if (performClickOrTap(service, n)) return true;
            }
        }
        // Fallback: recursive tree scan for Compose nodes where findAccessibilityNodeInfosByText misses contentDescription
        AccessibilityNodeInfo found = findNodeByExactDescOrText(root, exactLabel, 0);
        if (found != null) {
            boolean ok = performClickOrTap(service, found);
            try { found.recycle(); } catch (Exception ignored) {}
            return ok;
        }
        return false;
    }

    private static boolean performClickOrTap(AccessibilityService service, AccessibilityNodeInfo n) {
        AccessibilityNodeInfo cur = n;
        while (cur != null && !cur.isClickable()) {
            cur = cur.getParent();
        }
        if (cur != null && cur.isClickable() && cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return true;
        }
        return tapNodeBounds(service, n);
    }

    private static AccessibilityNodeInfo findNodeByExactDescOrText(AccessibilityNodeInfo node, String exactLabel, int depth) {
        if (node == null || depth > 20) return null;
        if (node.isVisibleToUser()) {
            CharSequence t = node.getText();
            CharSequence d = node.getContentDescription();
            if ((t != null && exactLabel.equalsIgnoreCase(t.toString().trim()))
                || (d != null && exactLabel.equalsIgnoreCase(d.toString().trim()))) {
                return AccessibilityNodeInfo.obtain(node);
            }
        }
        int c = node.getChildCount();
        for (int i = 0; i < c; i++) {
            AccessibilityNodeInfo ch = node.getChild(i);
            if (ch != null) {
                AccessibilityNodeInfo hit = findNodeByExactDescOrText(ch, exactLabel, depth + 1);
                try { ch.recycle(); } catch (Exception ignored) {}
                if (hit != null) return hit;
            }
        }
        return null;
    }

    private static boolean tapNodeBounds(AccessibilityService service, AccessibilityNodeInfo node) {
        if (service == null || node == null || Build.VERSION.SDK_INT < 24) return false;
        Rect r = new Rect();
        node.getBoundsInScreen(r);
        if (r.isEmpty()) return false;
        Path path = new Path();
        path.moveTo(r.exactCenterX(), r.exactCenterY());
        GestureDescription.Builder builder = new GestureDescription.Builder();
        builder.addStroke(new GestureDescription.StrokeDescription(path, 0L, 45L));
        return service.dispatchGesture(builder.build(), null, null);
    }

    private static boolean clickNodeByDescOrText(AccessibilityNodeInfo root, String[] labels) {
        for (String label : labels) {
            List<AccessibilityNodeInfo> list = root.findAccessibilityNodeInfosByText(label);
            if (list == null) continue;
            for (AccessibilityNodeInfo n : list) {
                if (n != null && n.isVisibleToUser()) {
                    AccessibilityNodeInfo cur = n;
                    while (cur != null && !cur.isClickable()) {
                        cur = cur.getParent();
                    }
                    if (cur != null && cur.isClickable()) {
                        return cur.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                    }
                }
            }
        }
        return false;
    }

    private static void showStatusPill(final Context ctx, final String text) {
        MAIN.post(() -> {
            try {
                if (windowManager == null) {
                    windowManager = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
                }
                if (windowManager == null) return;
                if (toastPillView == null) {
                    TextView tv = new TextView(ctx);
                    tv.setTextColor(TEXT_LIGHT);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                    int hp = dp(ctx, 14);
                    int vp = dp(ctx, 8);
                    tv.setPadding(hp, vp, hp, vp);
                    GradientDrawable gd = new GradientDrawable();
                    gd.setColor(BG_PILL);
                    gd.setCornerRadius(dp(ctx, 18));
                    gd.setStroke(dp(ctx, 1), STROKE_GRAY);
                    tv.setBackground(gd);

                    WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                        WindowManager.LayoutParams.WRAP_CONTENT,
                        WindowManager.LayoutParams.WRAP_CONTENT,
                        Build.VERSION.SDK_INT >= 22
                            ? WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
                            : WindowManager.LayoutParams.TYPE_SYSTEM_OVERLAY,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                        PixelFormat.TRANSLUCENT
                    );
                    lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
                    lp.y = dp(ctx, 56);
                    windowManager.addView(tv, lp);
                    toastPillView = tv;
                }
                toastPillView.setText(text);
                MAIN.removeCallbacks(HIDE_PILL_RUNNABLE);
                MAIN.postDelayed(HIDE_PILL_RUNNABLE, 1600L);
            } catch (Exception ignored) {}
        });
    }

    private static void removePillOverlay() {
        if (toastPillView != null && windowManager != null) {
            try {
                windowManager.removeViewImmediate(toastPillView);
            } catch (Exception ignored) {}
        }
        toastPillView = null;
    }

    private static int dp(Context ctx, int dp) {
        return UiThemeHelper.dp(ctx, dp);
    }
}
