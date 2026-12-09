package fr.cnrs.opentheso.setting.ui;

import fr.cnrs.opentheso.setting.model.IdentifierServerType;
import org.apache.commons.lang3.StringUtils;

public final class IdentifierServerSelection {

    private IdentifierServerSelection() {
    }

    public static void applyExclusive(PreferenceEditor editor, String componentId) {
        if (editor == null || StringUtils.isBlank(componentId)) {
            return;
        }
        boolean enabled = switch (componentId) {
            case "previewUseArkLocal" -> editor.isUseArkLocal();
            case "previewUseHandle" -> editor.isUseHandle();
            case "previewUseOpenArk" -> editor.isUseOpenArk();
            default -> false;
        };
        if (!enabled) {
            syncType(editor);
            return;
        }
        editor.setUseArkLocal("previewUseArkLocal".equals(componentId));
        editor.setUseHandle("previewUseHandle".equals(componentId));
        editor.setUseOpenArk("previewUseOpenArk".equals(componentId));
        syncType(editor);
    }

    public static void syncType(PreferenceEditor editor) {
        if (editor == null) {
            return;
        }
        if (editor.isUseOpenArk()) {
            editor.setIdentifierServerType(IdentifierServerType.OPENARK);
        } else if (editor.isUseHandle()) {
            editor.setIdentifierServerType(IdentifierServerType.HANDLE);
        } else if (editor.isUseArkLocal()) {
            editor.setIdentifierServerType(IdentifierServerType.ARK_LOCAL);
        } else {
            editor.setIdentifierServerType(IdentifierServerType.NONE);
        }
    }
}
