package dev.obsidian.parent;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ParentTransformTest {

    private static final double EPS = 1e-9;

    /** The direction a camera looks, the way Minecraft computes it from yaw and pitch. */
    private static double[] minecraftForward(double yaw, double pitch) {
        double y = Math.toRadians(yaw);
        double p = Math.toRadians(pitch);
        return new double[]{-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p)};
    }

    private static void assertVec(double[] expected, double[] actual, double eps) {
        for (int i = 0; i < 3; i++) {
            assertEquals(expected[i], actual[i], eps, "component " + i);
        }
    }

    private static void assertSamePose(CameraPose expected, CameraPose actual, double eps) {
        assertEquals(expected.x(), actual.x(), eps, "x");
        assertEquals(expected.y(), actual.y(), eps, "y");
        assertEquals(expected.z(), actual.z(), eps, "z");
        assertTrue(ParentTransform.orientation(expected.yaw(), expected.pitch(), expected.roll())
                .sameRotation(ParentTransform.orientation(actual.yaw(), actual.pitch(), actual.roll()), 1e-9),
            () -> "rotation " + expected + " vs " + actual);
    }

    @Test
    void orientationMatchesMinecraftLookDirection() {
        for (double yaw = -180; yaw <= 180; yaw += 45) {
            for (double pitch = -90; pitch <= 90; pitch += 30) {
                double[] forward = ParentTransform.orientation(yaw, pitch, 0).rotate(0, 0, -1);
                assertVec(minecraftForward(yaw, pitch), forward, 1e-9);
            }
        }
        // Roll turns the view around the look direction, it doesn't change it.
        assertVec(minecraftForward(30, 20), ParentTransform.orientation(30, 20, 45).rotate(0, 0, -1), 1e-9);
    }

    @Test
    void nullWithoutRotationOnlyMovesChildren() {
        CameraPose nul = new CameraPose(10, 64, -5, 0, 0, 0);
        CameraPose local = new CameraPose(1, 2, 3, 40, 10, 5);
        CameraPose world = ParentTransform.toWorld(nul, local);
        assertEquals(new CameraPose(11, 66, -2, 40, 10, 5).x(), world.x(), EPS);
        assertEquals(66, world.y(), EPS);
        assertEquals(-2, world.z(), EPS);
        assertEquals(40, world.yaw(), 1e-7);
        assertEquals(10, world.pitch(), 1e-7);
        assertEquals(5, world.roll(), 1e-7);
        assertSamePose(local, ParentTransform.toLocal(nul, world), 1e-9);
    }

    @Test
    void childWithZeroLocalValuesSitsAtTheNullsView() {
        CameraPose nul = new CameraPose(3, 70, 8, 123, -35, 12);
        CameraPose world = ParentTransform.toWorld(nul, CameraPose.ORIGIN);
        assertEquals(123, world.yaw(), 1e-7);
        assertEquals(-35, world.pitch(), 1e-7);
        assertEquals(12, world.roll(), 1e-7);
        assertSamePose(nul, world, 1e-9);
    }

    @Test
    void turningTheNullSwingsTheChildAroundIt() {
        // A child 5 blocks in front of the null (yaw 0 looks along +Z). Turn the null to yaw 90 (looking along -X):
        // the child is still 5 blocks in front of it and looks the same way.
        CameraPose local = new CameraPose(0, 0, 5, 0, 0, 0);
        CameraPose world = ParentTransform.toWorld(new CameraPose(0, 0, 0, 90, 0, 0), local);
        assertEquals(-5, world.x(), EPS);
        assertEquals(0, world.y(), EPS);
        assertEquals(0, world.z(), EPS);
        assertEquals(90, world.yaw(), 1e-7);
        // Tilting the null down by 90 puts the child straight below it, looking down.
        CameraPose down = ParentTransform.toWorld(new CameraPose(0, 0, 0, 0, 90, 0), local);
        assertEquals(0, down.x(), EPS);
        assertEquals(-5, down.y(), EPS);
        assertEquals(0, down.z(), 1e-9);
        assertEquals(90, down.pitch(), 1e-6);
    }

    @Test
    void worldAndLocalRoundTrip() {
        Random random = new Random(7);
        for (int i = 0; i < 500; i++) {
            CameraPose nul = randomPose(random);
            CameraPose local = randomPose(random);
            CameraPose world = ParentTransform.toWorld(nul, local);
            assertTrue(world.pitch() >= -90 - 1e-9 && world.pitch() <= 90 + 1e-9, "pitch in Minecraft's range");
            assertSamePose(local, ParentTransform.toLocal(nul, world), 1e-7);
            assertSamePose(world, ParentTransform.toWorld(nul, ParentTransform.toLocal(nul, world)), 1e-7);
        }
    }

    @Test
    void straightUpAndDownKeepTheRollHint() {
        for (double pitch : new double[]{90, -90}) {
            CameraPose nul = new CameraPose(0, 0, 0, 30, 0, 0);
            CameraPose world = new CameraPose(1, 2, 3, 75, pitch, 20);
            CameraPose local = ParentTransform.toLocal(nul, world);
            assertEquals(pitch, local.pitch(), 1e-6);
            assertEquals(20, local.roll(), 1e-6, "roll hint kept");
            assertSamePose(world, ParentTransform.toWorld(nul, local), 1e-7);
        }
    }

    @Test
    void anglesStayContinuousInsteadOfWrapping() {
        CameraPose world = ParentTransform.toWorld(new CameraPose(0, 0, 0, 350, 0, 0), new CameraPose(0, 0, 0, 20, 0, 0));
        assertEquals(370, world.yaw(), 1e-7);
        CameraPose back = ParentTransform.toLocal(new CameraPose(0, 0, 0, -400, 0, 0), new CameraPose(0, 0, 0, 720, 0, 0));
        assertEquals(1120, back.yaw(), 1e-7);
        assertEquals(725, ParentTransform.near(5, 700), EPS);
        assertEquals(-175, ParentTransform.near(185, -170), EPS);
    }

    @Test
    void unchangedKeyframesKeepTheirLocalValues() {
        CameraPose nul = new CameraPose(0, 0, 0, 45, 0, 0);
        CameraPose local = new CameraPose(1, 0, 4, 10, 5, 0);
        CameraPose world = ParentTransform.toWorld(nul, local);
        ParentLink link = new ParentLink("n1", local, world);
        // The null moved: the keyframe's world values are stale but not edited, so local values stay.
        ParentSyncLogic.LocalUpdate moved = ParentSyncLogic.updateLocal(link, world, new CameraPose(5, 5, 5, 90, 0, 0));
        assertSame(local, moved.local());
        assertFalse(moved.positionEdited());
        assertFalse(moved.rotationEdited());
    }

    @Test
    void newKeyframesAreConvertedFromTheView() {
        CameraPose nul = new CameraPose(4, 60, 4, 90, 0, 0);
        CameraPose view = new CameraPose(0, 61, 4, 80, 10, 0);
        ParentSyncLogic.LocalUpdate update = ParentSyncLogic.updateLocal(ParentLink.fresh("n1"), view, nul);
        assertTrue(update.positionEdited() && update.rotationEdited());
        assertSamePose(view, ParentTransform.toWorld(nul, update.local()), 1e-9);
        assertSamePose(view, ParentTransform.toWorld(nul, ParentSyncLogic.updateLocal(null, view, nul).local()), 1e-9);
    }

    @Test
    void editingThePositionKeepsTheRotationRelative() {
        CameraPose nul = new CameraPose(0, 0, 0, 90, 0, 0);
        CameraPose local = new CameraPose(0, 0, 5, 15, 0, 0);
        CameraPose world = ParentTransform.toWorld(nul, local);
        ParentLink link = new ParentLink("n1", local, world);
        CameraPose typed = new CameraPose(world.x(), world.y() + 2, world.z(), world.yaw(), world.pitch(), world.roll());
        ParentSyncLogic.LocalUpdate update = ParentSyncLogic.updateLocal(link, typed, nul);
        assertTrue(update.positionEdited());
        assertFalse(update.rotationEdited());
        assertEquals(15, update.local().yaw(), EPS);
        assertEquals(2, update.local().y(), 1e-9);
        assertEquals(5, update.local().z(), 1e-9);
    }

    @Test
    void idsAndArrays() {
        String id = ParentIds.fresh(java.util.Set.of());
        assertTrue(ParentIds.valid(id));
        assertFalse(ParentIds.valid(""));
        assertFalse(ParentIds.valid("a b"));
        assertFalse(ParentIds.valid(null));
        CameraPose pose = new CameraPose(1, 2, 3, 4, 5, 6);
        assertEquals(pose, CameraPose.fromArray(pose.toArray()));
        assertNull(CameraPose.fromArray(new double[]{1, 2}));
        assertNull(CameraPose.fromArray(new double[]{1, 2, 3, 4, 5, Double.NaN}));
        assertNotNull(ParentLink.fresh("n1"));
    }

    private static CameraPose randomPose(Random random) {
        return new CameraPose(
            random.nextDouble() * 200 - 100, random.nextDouble() * 100, random.nextDouble() * 200 - 100,
            random.nextDouble() * 720 - 360, random.nextDouble() * 178 - 89, random.nextDouble() * 120 - 60);
    }
}
