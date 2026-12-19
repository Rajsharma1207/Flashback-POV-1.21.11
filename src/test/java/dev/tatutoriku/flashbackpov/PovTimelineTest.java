package dev.tatutoriku.flashbackpov;

import com.moulberry.flashback.keyframe.impl.CameraKeyframe;
import com.moulberry.flashback.keyframe.types.CameraKeyframeType;
import com.moulberry.flashback.state.KeyframeTrack;
import com.google.gson.Gson;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class PovTimelineTest {
    private static final UUID A = UUID.randomUUID(), B = UUID.randomUUID();

    // Flashback's constructors register key bindings and require a running game.
    private static PovKeyframe key(UUID uuid) {
        return new Gson().fromJson("{\"target\":\"" + uuid + "\"}", PovKeyframe.class);
    }



    @Test void recorderIsSelectedAtFrameZero() {
        var track=new KeyframeTrack(PovKeyframe.TYPE);
        track.keyframesByTick.put(0,key(PovKeyframe.SELF));
        track.keyframesByTick.put(100,key(PovKeyframe.SELF));
        assertEquals(PovKeyframe.SELF,PovTimeline.select(List.of(track),0));
        assertNull(PovTimeline.select(List.of(track),100));
    }

    @Test void requiresTwoMarkersAndChangesAtLeftEdge() {
        var track = new KeyframeTrack(PovKeyframe.TYPE);
        var tracks = List.of(track);
        track.keyframesByTick.put(10, key(A));
        assertNull(PovTimeline.select(tracks, 10));
        assertEquals(-1,PovTimeline.firstActive(tracks,0,100));
        track.keyframesByTick.put(20, key(B));
        track.keyframesByTick.put(50, key(A));
        assertNull(PovTimeline.select(tracks, 9.99));
        assertEquals(A, PovTimeline.select(tracks, 10));
        assertEquals(A, PovTimeline.select(tracks, 19.99));
        assertEquals(B, PovTimeline.select(tracks, 20));
        assertNull(PovTimeline.select(tracks, 50));
    }

    @Test void topActiveCameraWinsAndMutedTracksAreSkipped() {
        var first = new KeyframeTrack(PovKeyframe.TYPE);
        first.keyframesByTick.put(5, key(A));
        first.keyframesByTick.put(10, key(A));
        var second = new KeyframeTrack(PovKeyframe.TYPE);
        second.keyframesByTick.put(0, key(B));
        second.keyframesByTick.put(15, key(B));
        var camera = new KeyframeTrack(CameraKeyframeType.INSTANCE);
        var cameraKey = new Gson().fromJson("{\"interpolationType\":\"LINEAR\"}", CameraKeyframe.class);
        camera.keyframesByTick.put(6, cameraKey);
        camera.keyframesByTick.put(8, cameraKey);
        var tracks = List.of(camera, first, second);
        assertEquals(0,PovTimeline.firstActive(tracks,-1,-1));
        assertEquals(-1,PovTimeline.firstActive(tracks,6,8));
        assertEquals(9,PovTimeline.firstActive(tracks,6,12));
        assertEquals(-1,PovTimeline.firstActive(tracks,15,21));
        assertEquals(A, PovTimeline.select(tracks, 5));
        assertNull(PovTimeline.select(tracks, 7));
        assertEquals(A, PovTimeline.select(tracks, 9));
        assertEquals(A, PovTimeline.select(List.of(first, camera), 7));
        camera.enabled = false;
        assertEquals(A, PovTimeline.select(tracks, 7));
        assertEquals(B, PovTimeline.select(tracks, 10));
        first.enabled = false;
        assertEquals(B, PovTimeline.select(tracks, 7));
    }
}
