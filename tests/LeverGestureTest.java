import com.example.spacecraft.client.LeverGesture;

public final class LeverGestureTest {
    public static void main(String[] args) {
        LeverGesture down = new LeverGesture(false);
        check(!down.isUp() && !down.hasChoice(), "starts down with no pending choice");
        down.drag(-3); check(!down.hasChoice(), "small motion ignored");
        down.drag(-4); check(down.isUp() && down.hasChoice(), "up drag selects up");
        down.drag(16); check(!down.isUp(), "reverse drag selects down");
        down.choose(true); check(down.isUp(), "direct up button selection");
        LeverGesture up = new LeverGesture(true);
        up.drag(Double.NaN); check(up.isUp() && !up.hasChoice(), "invalid drag ignored");
        up.drag(7); check(!up.isUp() && up.hasChoice(), "down drag selects down");
        System.out.println("Lever gesture tests passed");
    }
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
