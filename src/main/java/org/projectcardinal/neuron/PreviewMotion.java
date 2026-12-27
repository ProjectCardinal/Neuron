package org.projectcardinal.neuron;

/** Frame-independent camera in skin pixels. The neutral pivot is halfway from boots to crown. */
final class PreviewMotion {
    record Frame(float bones, float zoom, float x, float y) {
        static final Frame PLAYER = new Frame(0, 1, 0, 16);
        static final Frame SKELETON = new Frame(1, 1, 0, 16);

        Frame toward(Frame end, double progress) {
            float t = (float) Math.clamp(progress, 0, 1);
            t = t * t * (3 - 2 * t);
            return new Frame(bones + (end.bones - bones) * t, zoom + (end.zoom - zoom) * t,
                    x + (end.x - x) * t, y + (end.y - y) * t);
        }
    }

    private static final long ENTER = 600_000_000L, FOCUS = 360_000_000L, EXIT = 460_000_000L;
    private final long opened;
    private long changed;
    private Frame from = Frame.PLAYER;
    private Frame goal = Frame.SKELETON;
    private boolean leaving;

    PreviewMotion(long now) { opened = changed = now; }
    boolean leaving() { return leaving; }
    boolean done(long now) { return leaving && now - changed >= EXIT; }

    Frame sample(long now, Frame focus, boolean reducedMotion) {
        if (reducedMotion) return leaving ? Frame.PLAYER : Frame.SKELETON;
        if (leaving) return from.toward(Frame.PLAYER, (now - changed) / (double) EXIT);
        if (now - opened < ENTER) return Frame.PLAYER.toward(Frame.SKELETON, (now - opened) / (double) ENTER);
        Frame current = from.toward(goal, (now - changed) / (double) FOCUS);
        if (!focus.equals(goal)) {
            from = current;
            goal = focus;
            changed = now;
        }
        return current;
    }

    void exit(long now) {
        if (leaving) return;
        from = sample(now, goal, false);
        leaving = true;
        changed = now;
    }
}
