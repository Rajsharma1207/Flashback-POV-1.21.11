package dev.tatutoriku.flashbackpov;

import com.moulberry.flashback.keyframe.change.*;
import com.moulberry.flashback.keyframe.interpolation.InterpolationType;
import com.moulberry.flashback.state.EditorState;
import com.moulberry.flashback.state.KeyframeTrack;

import java.util.List;
import java.util.UUID;

public final class PovTimeline {
    /** The replay time being rendered: the export clock while exporting, else the editor's partial tick. */
    static double replayTime(com.moulberry.flashback.playback.ReplayServer server) {
        return com.moulberry.flashback.Flashback.isExporting()
                ? com.moulberry.flashback.Flashback.EXPORT_JOB.getSettings().startTick()
                        + com.moulberry.flashback.Flashback.EXPORT_JOB.getCurrentTickDouble()
                : server.getPartialReplayTick();
    }

    public static int firstActive(EditorState state, int start, int end) {
        if (state==null || !FlashbackPov.settings.playback) return -1;
        long stamp=state.acquireRead();
        try { return firstActive(state.getCurrentScene(stamp).keyframeTracks,start,end); }
        finally { state.release(stamp); }
    }

    static int firstActive(List<KeyframeTrack> tracks, int start, int end) {
        int from=Math.max(0,start), to=end<0?Integer.MAX_VALUE:end;
        // Track priority can only change at a start, end or the tick after an inclusive camera end.
        var boundaries=new java.util.TreeSet<Integer>();
        boundaries.add(from);
        for (var track:tracks) {
            var keys=track.keyframesByTick;
            if (!track.enabled || keys.isEmpty()) continue;
            boundaries.add(keys.firstKey());
            boundaries.add(keys.lastKey());
            if (keys.lastKey()<Integer.MAX_VALUE) boundaries.add(keys.lastKey()+1);
        }
        for (int tick:boundaries.tailSet(from)) {
            if (tick>to) break;
            if (select(tracks,tick)!=null) return tick;
        }
        return -1;
    }

    public static UUID soundSource(EditorState state, int tick) {
        if (state.audioSourceEntity!=null || !FlashbackPov.settings.playback) return state.audioSourceEntity;
        return select(state,tick);
    }

    static UUID select(EditorState state, double time) {
        if (state == null) return null;
        long stamp = state.acquireRead();
        try { return select(state.getCurrentScene(stamp).keyframeTracks, time); }
        finally { state.release(stamp); }
    }

    static UUID select(List<KeyframeTrack> tracks, double time) {
        if (!Double.isFinite(time) || time < 0) return null;
        int tick = (int)time;
        for (var track : tracks) {
            var keys = track.keyframesByTick;
            if (!track.enabled || keys.isEmpty() || tick < keys.firstKey()) continue;
            if (track.keyframeType == PovKeyframe.TYPE) {
                // Consecutive markers form [start,end), as with a timelapse track.
                if (tick < keys.lastKey()) return ((PovKeyframe)keys.floorEntry(tick).getValue()).target();
                continue;
            }
            var change = track.keyframeType.keyframeChangeType();
            if (change == KeyframeChangeCameraPosition.class || change == KeyframeChangeCameraPositionOrbit.class
                    || change == KeyframeChangeTrackEntity.class) {
                // Same active range as KeyframeTrack.createKeyframeChange, excluding last-value fallback.
                if (tick <= keys.lastKey() || keys.lastEntry().getValue().interpolationType() == InterpolationType.HOLD)
                    return null;
            }
        }
        return null;
    }
}
