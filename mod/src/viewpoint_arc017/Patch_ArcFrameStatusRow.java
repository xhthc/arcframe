package viewpoint_arc017;

import imgui.ImGui;
import imgui.flag.ImGuiCol;
import java.util.function.BiFunction;
import me.zed_0xff.zombie_buddy.Patch;
import viewpoint.platform.AddonsView;

// SettingsPage.value is plain text. Only tint the existing ArcFrame value; Viewpoint draws the row.
@Patch(className = "viewpoint.platform.AddonSettingsPage", methodName = "row", strictMatch = true)
public final class Patch_ArcFrameStatusRow {
    @Patch.OnEnter
    public static void enter(@Patch.Argument(0) AddonsView view, @Patch.Argument(1) String id,
                             @Patch.Argument(2) int index, @Patch.Argument(3) AddonsView.PageItem item,
                             @Patch.Argument(4) BiFunction<?, ?, ?> settings, @Patch.Local("arcTint") boolean tinted) {
        tinted = Patch_ArcFrameStatusRow.tint(view, id, index, item);
    }

    public static boolean tint(AddonsView view, String id, int index, AddonsView.PageItem item) {
        if (!ArcCompatibility.supported()) return false;
        if (view == null || item == null || !"intel-arc-fix".equals(id) || !"Patch status".equals(item.text())) return false;
        String text = view.value(id, index);
        if (text == null || text.isEmpty()) return false;
        if (text.startsWith("ACTIVE \u00b7 OK")) ImGui.pushStyleColor(ImGuiCol.Text, 76, 194, 122, 255);
        else if (text.startsWith("INACTIVE")) ImGui.pushStyleColor(ImGuiCol.Text, 255, 90, 90, 255);
        else ImGui.pushStyleColor(ImGuiCol.Text, 249, 194, 48, 255);
        return true;
    }

    @Patch.OnExit(onThrowable = Throwable.class)
    public static void exit(@Patch.Local("arcTint") boolean tinted) {
        if (tinted) ImGui.popStyleColor();
    }
}
