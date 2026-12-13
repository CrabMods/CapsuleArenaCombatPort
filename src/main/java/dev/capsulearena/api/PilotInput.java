package dev.capsulearena.api;

public record PilotInput(int slot, float forward, boolean boost, boolean fire,
                   float strafe, boolean jump, boolean jumpEdge, int quickDashDirection) {
    public PilotInput(int slot, float forward, boolean boost, boolean fire,
                float strafe, boolean jump, boolean jumpEdge) {
        this(slot, forward, boost, fire, strafe, jump, jumpEdge, 0);
    }

    public PilotInput(int slot, float forward, boolean boost, boolean fire) {
        this(slot, forward, boost, fire, 0, false, false);
    }
    public static final PilotInput NEUTRAL = new PilotInput(-1, 0, false, false);
}
