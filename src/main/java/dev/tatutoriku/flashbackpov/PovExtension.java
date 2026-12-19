package dev.tatutoriku.flashbackpov;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.KeyframeType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;

/** Optional integration. The base client never registers a network channel. */
public abstract class PovExtension {
    static PovExtension instance;
    public static void onSaved(Path source,Path dest) { if (instance!=null) instance.saved(source,dest); }
    public static void register(PovExtension extension) { instance=extension; }
    public abstract void saved(Path source, Path dest);
    abstract boolean controls(Minecraft mc,List<AbstractWidget> widgets,int width,int height);
    abstract KeyframeType.KeyframeCreatePopup<PovKeyframe> popup();
    abstract void edit(PovKeyframe frame, Consumer<Consumer<Keyframe>> update);
    abstract List<Source> sources(Path archive,UUID owner) throws java.io.IOException;
    record Source(Path root,java.util.function.DoubleUnaryOperator time) {}
}
