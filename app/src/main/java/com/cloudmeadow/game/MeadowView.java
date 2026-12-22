package com.cloudmeadow.game;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeProvider;

import com.cloudmeadow.game.core.Deal;
import com.cloudmeadow.game.core.Player;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import static com.cloudmeadow.game.Ink.*;

/** The canvas and its accessibility tree share one hit map. */
final class MeadowView extends View {
    enum Page { HOME, GAME, SKINS, TILES, FLOCK, PRIZE, WELCOME }
    enum Popup { NONE, SETTINGS, HELP, REDEAL, IMPORT, MANAGE_TILES, DELETE_TILE, LEAVE_EDITOR }
    final MainActivity host;
    final Player p;
    final Art art;
    final Ink u;
    final BoardScene board;
    final Gallery gallery;
    final TileManager tileManager;
    final Menus menus;
    final Pasture pasture;
    Page page, galleryOrigin = Page.HOME;
    Popup modal = Popup.NONE;
    private final ArrayDeque<Popup> ancestors = new ArrayDeque<>();
    int chosen = -1, adopted = -1;
    long now, entered;
    float h, scale, originX, originY;
    private int topInset, bottomInset, leftInset, rightInset;
    private final Access access;
    private final AccessibilityManager manager;
    private String note = "";
    private long noteUntil;
    private String pressed;
    private float downX, downY;
    private int pointer = -1;
    private int keyboard = -1;
    private boolean animating;
    final List<Target> targets = new ArrayList<>();

    static final class Target {
        final String id, label;
        final RectF area;
        final Runnable action;

        Target(String id, String label, float x, float y, float w, float h, Runnable action) {
            this.id = id;
            this.label = label;
            this.area = new RectF(x - w / 2, y - h / 2, x + w / 2, y + h / 2);
            this.action = action;
        }
    }

    MeadowView(MainActivity context) {
        super(context);
        host = context;
        p = context.player;
        art = context.art;
        u = new Ink(art);
        manager = (AccessibilityManager) context.getSystemService(Context.ACCESSIBILITY_SERVICE);
        access = new Access();
        board = new BoardScene(this);
        gallery = new Gallery(this);
        tileManager = new TileManager(this);
        menus = new Menus(this);
        pasture = new Pasture(this);
        page = p.justWon() ? Page.PRIZE : Page.HOME;
        entered = SystemClock.uptimeMillis();
        setFocusable(true);
        setClickable(true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        setKeepScreenOn(page == Page.GAME);
    }

    void insets(int left, int top, int right, int bottom) {
        leftInset = left; topInset = top; rightInset = right; bottomInset = bottom;
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        drawFrame(canvas, SystemClock.uptimeMillis());
    }

    void drawFrame(Canvas canvas, long frameTime) {
        float sw = getWidth() - leftInset - rightInset, sh = getHeight() - topInset - bottomInset;
        if (sw <= 0 || sh <= 0) return;
        scale = Math.min(sw / WIDTH, sh / 614f);
        h = Math.min(965, sh / scale);
        originX = leftInset + (sw - scale * WIDTH) / 2;
        originY = topInset + (sh - scale * h) / 2;
        now = frameTime;
        animating = false;
        targets.clear();
        canvas.save();
        canvas.translate(originX, originY);
        canvas.scale(scale, scale);
        u.c = canvas;
        u.background(-originX / scale, -originY / scale, getWidth() / scale, getHeight() / scale,
                page == Page.HOME || page == Page.WELCOME ? .292f : page == Page.PRIZE ? .24f : .179f);
        switch (page) {
            case HOME: pasture.home(); break;
            case PRIZE: pasture.prize(); break;
            case WELCOME: pasture.welcome(); break;
            case GAME: board.draw(); break;
            default: gallery.draw();
        }
        if (modal != Popup.NONE) {
            targets.clear();
            menus.draw();
        }
        if (pressed != null) {
            Target target = find(pressed);
            if (target != null) {
                RectF r = target.area;
                u.box(r.centerX(), r.centerY(), r.width() - 2, r.height() - 2,
                        Math.min(17, r.height() / 3), 0x24604224);
            }
        }
        if (keyboard >= 0 && keyboard < targets.size()) focusRing(keyboard);
        if (access.focused >= 0 && access.focused < targets.size()) focusRing(access.focused);
        if (now < noteUntil) {
            float y = h - 44;
            if (page == Page.GAME && modal == Popup.NONE) y = board.messageY();
            u.box(CX, y, Math.min(364, 44 + note.length() * 16), 39, 19, 0xf144392a);
            u.fit(note, CX, y, 15, WHITE, 346);
        }
        canvas.restore();
        u.c = null;
        if (animating && isShown()) postInvalidateOnAnimation();
    }

    private void focusRing(int index) {
        RectF r = targets.get(index).area;
        u.border(r.centerX(), r.centerY(), r.width(), r.height(), 9, 0xff006fc2, 2.8f);
    }

    void dim() { u.c.drawColor(0x7936291b); }
    void animateFrame() { if (!p.reducedMotion) animating = true; }
    float wave(float divisor, float amplitude) {
        if (p.reducedMotion || modal != Popup.NONE) return 0;
        if (isShown()) postInvalidateDelayed(45);
        return (float) Math.sin(now / divisor) * amplitude;
    }

    void target(String id, String label, float x, float y, float width, float height, Runnable action) {
        targets.add(new Target(id, label, x, y, width, height, action));
    }

    void icon(String id, String label, float x, float y, String artName, Runnable action) {
        u.bubbleIcon(x, y, artName);
        target(id, label, x, y, 49, 50, action);
    }

    void chip(String id, String text, float x, float y, float w, float height, int kind, Runnable action) {
        u.chip(x, y, w, height, text, kind);
        if (action != null) target(id, text, x, y, w + 2, Math.max(40, height + 5), action);
    }

    void button(String id, String text, float x, float y, float w, float height, Runnable action) {
        u.button(x, y, w, height, text);
        target(id, text, x, y, w + 2, height + 6, action);
    }

    Target find(String id) {
        for (Target t : targets) if (id.equals(t.id)) return t;
        return null;
    }

    private int hit(float x, float y) {
        for (int i = targets.size() - 1; i >= 0; i--) if (targets.get(i).area.contains(x, y)) return i;
        return -1;
    }

    private void run(Target t) {
        if (t == null) return;
        noteUntil = 0;
        if (!t.id.startsWith("tile-") && !t.id.startsWith("tool-") && !t.id.startsWith("park-"))
            sound(Sounds.TAP);
        t.action.run();
        invalidate();
        if (manager.isEnabled()) sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (scale <= 0) return true;
        boolean editing = page == Page.TILES && modal == Popup.NONE;
        int index = event.getActionIndex();
        float x = (event.getX(index) - originX) / scale;
        float y = (event.getY(index) - originY) / scale;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                pointer = event.getPointerId(0);
                keyboard = -1;
                downX = x; downY = y;
                int idx = hit(x, y);
                pressed = idx < 0 ? null : targets.get(idx).id;
                if (editing) gallery.editor.begin(pressed, x, y);
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                int pos = event.findPointerIndex(pointer);
                if (pos >= 0) {
                    float px = (event.getX(pos) - originX) / scale;
                    float py = (event.getY(pos) - originY) / scale;
                    if ((editing && gallery.editor.move(px, py)) || Math.hypot(px - downX, py - downY) > 18) {
                        pressed = null;
                        invalidate();
                    }
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP:
                if (pointer != event.getPointerId(index)) return true;
                pointer = -1;
                String id = pressed;
                pressed = null;
                if (editing && gallery.editor.end(x, y)) {
                    invalidate();
                    if (manager.isEnabled()) sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);
                    return true;
                }
                if ((modal == Popup.MANAGE_TILES || (modal == Popup.NONE && isGallery()))
                        && Math.abs(x - downX) > 50 && Math.abs(x - downX) > Math.abs(y - downY) * 1.3f) {
                    int delta = x > downX ? -1 : 1;
                    if (modal == Popup.MANAGE_TILES) tileManager.turn(delta);
                    else gallery.turn(delta);
                } else if (id != null && Math.hypot(x - downX, y - downY) < 22) {
                    Target target = find(id);
                    boolean card = id.startsWith("tile-") || id.startsWith("park-");
                    if (target != null && (!card || target.area.contains(x, y))) {
                        performClick();
                        run(target);
                    }
                } else if (Math.hypot(x - downX, y - downY) < 12 && page == Page.GAME
                        && modal == Popup.NONE && !p.active().full()) {
                    board.blockedAt(downX, downY);
                }
                invalidate();
                return true;
            case MotionEvent.ACTION_CANCEL:
                cancelTouch(); return true;
            default: return true;
        }
    }

    void cancelTouch() {
        pointer = -1;
        pressed = null;
        gallery.editor.cancel();
        invalidate();
    }

    @Override public boolean performClick() {
        super.performClick();
        return true;
    }

    @Override public boolean onKeyDown(int code, KeyEvent e) {
        int n = targets.size();
        if (n > 0 && (code == KeyEvent.KEYCODE_TAB || code == KeyEvent.KEYCODE_DPAD_LEFT
                || code == KeyEvent.KEYCODE_DPAD_RIGHT || code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN)) {
            int direction = e.isShiftPressed() || code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_UP ? -1 : 1;
            keyboard = keyboard < 0 ? 0 : (keyboard + n + direction) % n;
            invalidate();
            return true;
        }
        if (keyboard >= 0 && keyboard < n && (code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_DPAD_CENTER)) {
            run(targets.get(keyboard));
            return true;
        }
        return super.onKeyDown(code, e);
    }

    void save() { host.store.save(p); }
    void checkpoint() { host.store.flush(p); }
    void sound(int sound) { host.sounds.play(this, sound); }
    void note(String str) {
        note = str;
        noteUntil = SystemClock.uptimeMillis() + 1650;
        postInvalidateDelayed(1700);
        invalidate();
        if (manager.isEnabled()) announceForAccessibility(str);
    }

    void changed() {
        keyboard = -1;
        access.focused = -1;
        access.hovered = -1;
        cancelTouch();
        targets.clear();
        noteUntil = 0;
        invalidate();
    }

    void show(Page next) {
        modal = Popup.NONE;
        ancestors.clear();
        if (next == Page.HOME && (page == Page.GAME || page == Page.PRIZE)) {
            p.leaveResult();
            checkpoint();
        }
        art.releaseUnused(p);
        page = next;
        entered = SystemClock.uptimeMillis();
        setKeepScreenOn(page == Page.GAME);
        changed();
    }

    void popup(Popup next) {
        if (modal != Popup.NONE) ancestors.push(modal);
        modal = next;
        changed();
    }

    void closePopup() {
        modal = ancestors.isEmpty() ? Popup.NONE : ancestors.pop();
        changed();
    }

    void openGallery(Page next) {
        galleryOrigin = page;
        gallery.open(next);
        show(next);
    }

    boolean isGallery() { return page == Page.TILES || page == Page.SKINS || page == Page.FLOCK; }

    String playLabel() {
        return p.canContinue() ? "继续挑战" : "开始游戏";
    }

    void play() {
        if (p.canContinue()) show(Page.GAME);
        else start();
    }

    void rewards() {
        if (!p.pending()) return;
        chosen = -1;
        show(Page.PRIZE);
    }

    // Bind positions at deal time. A resize or a pick never moves an outside pile.
    Deal.Piles pileLayout() {
        return h < 710 ? Deal.Piles.SIDES : h < 853 ? Deal.Piles.ROW : Deal.Piles.SPLIT;
    }

    void start() {
        if (!p.start(pileLayout())) { show(Page.PRIZE); return; }
        chosen = -1;
        board.newRound();
        checkpoint();
        show(Page.GAME);
    }

    void claim() {
        int id = p.adopt(chosen);
        if (id < 0) return;
        checkpoint();
        adopted = id;
        chosen = -1;
        sound(Sounds.SHEEP);
        show(Page.WELCOME);
    }

    boolean back() {
        if (modal != Popup.NONE) closePopup();
        else if (page == Page.HOME) return false;
        else if (page == Page.GAME && p.active().awaitingRevival()) return true;
        else if (isGallery()) gallery.dismiss();
        else show(Page.HOME);
        return true;
    }

    @Override public AccessibilityNodeProvider getAccessibilityNodeProvider() { return access; }

    @Override public boolean dispatchHoverEvent(MotionEvent e) {
        if (manager.isTouchExplorationEnabled() && scale > 0) {
            int i = e.getActionMasked() == MotionEvent.ACTION_HOVER_EXIT ? -1
                    : hit((e.getX() - originX) / scale, (e.getY() - originY) / scale);
            if (i != access.hovered) {
                if (access.hovered >= 0) access.event(access.hovered, AccessibilityEvent.TYPE_VIEW_HOVER_EXIT);
                access.hovered = i;
                if (i >= 0) access.event(i, AccessibilityEvent.TYPE_VIEW_HOVER_ENTER);
            }
            return true;
        }
        return super.dispatchHoverEvent(e);
    }

    private final class Access extends AccessibilityNodeProvider {
        int focused = -1, hovered = -1;

        @Override public AccessibilityNodeInfo createAccessibilityNodeInfo(int id) {
            if (id == HOST_VIEW_ID) {
                AccessibilityNodeInfo item = AccessibilityNodeInfo.obtain(MeadowView.this);
                onInitializeAccessibilityNodeInfo(item);
                for (int i = 0; i < targets.size(); i++) item.addChild(MeadowView.this, i);
                return item;
            }
            if (id < 0 || id >= targets.size()) return null;
            Target t = targets.get(id);
            AccessibilityNodeInfo n = AccessibilityNodeInfo.obtain();
            n.setSource(MeadowView.this, id);
            n.setParent(MeadowView.this);
            n.setClassName("android.widget.Button");
            n.setPackageName(getContext().getPackageName());
            n.setContentDescription(t.label);
            n.setVisibleToUser(isShown());
            n.setEnabled(true);
            n.setClickable(true);
            n.setFocusable(true);
            n.addAction(AccessibilityNodeInfo.ACTION_CLICK);
            n.setAccessibilityFocused(focused == id);
            n.addAction(focused == id ? AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS
                    : AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS);
            Rect r = new Rect((int)(originX + t.area.left * scale), (int)(originY + t.area.top * scale),
                    (int)(originX + t.area.right * scale), (int)(originY + t.area.bottom * scale));
            n.setBoundsInParent(r);
            int[] xy = new int[2];
            getLocationOnScreen(xy);
            r.offset(xy[0], xy[1]);
            n.setBoundsInScreen(r);
            return n;
        }

        @Override public boolean performAction(int id, int action, Bundle args) {
            if (id == HOST_VIEW_ID) return performAccessibilityAction(action, args);
            if (id < 0 || id >= targets.size()) return false;
            if (action == AccessibilityNodeInfo.ACTION_CLICK) {
                event(id, AccessibilityEvent.TYPE_VIEW_CLICKED);
                run(targets.get(id));
            } else if (action == AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS) {
                focused = id;
                event(id, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED);
            } else if (action == AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS) {
                focused = -1;
                event(id, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED);
            } else return false;
            invalidate();
            return true;
        }

        void event(int id, int type) {
            if (id < 0 || id >= targets.size() || getParent() == null) return;
            AccessibilityEvent e = AccessibilityEvent.obtain(type);
            e.setSource(MeadowView.this, id);
            e.setPackageName(getContext().getPackageName());
            e.setClassName("android.widget.Button");
            e.setContentDescription(targets.get(id).label);
            getParent().requestSendAccessibilityEvent(MeadowView.this, e);
        }
    }
}
