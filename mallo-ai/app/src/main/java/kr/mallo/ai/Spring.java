package kr.mallo.ai;

/** A damped spring, so icons shoot out and settle instead of sliding. */
final class Spring {
    float x;
    float target;
    private float v;
    private final float stiffness;
    private final float damping;

    Spring(float stiffness, float dampingRatio) {
        this.stiffness = stiffness;
        this.damping = (float) (2 * dampingRatio * Math.sqrt(stiffness));
    }

    void snap(float to) {
        x = target = to;
        v = 0;
    }

    void step(float seconds) {
        int n = Math.max(1, (int) Math.ceil(seconds / 0.004f));
        float h = seconds / n;
        for (int i = 0; i < n; i++) {
            v += (stiffness * (target - x) - damping * v) * h;
            x += v * h;
        }
    }
}
