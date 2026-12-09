package fr.cnrs.opentheso.shared.ui;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Named;
import lombok.RequiredArgsConstructor;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Aide contextuelle des fenêtres d'action ({@code includes/help-panel.xhtml}).
 * Les textes sont dans les fichiers de langue, sous {@code help.<clé>.} :
 * {@code title}, puis {@code step1}, {@code step2}… et {@code tip1}, {@code tip2}… (on s'arrête au premier absent).
 */
@RequestScoped
@Named("helpBean")
@RequiredArgsConstructor
public class HelpBean implements Serializable {

    private static final int MAX_ITEMS = 12;

    private final transient LocaleBean localeBean;

    public String title(String helpKey) {
        return localeBean.getMsg("help." + helpKey + ".title");
    }

    public List<String> steps(String helpKey) {
        return numbered("help." + helpKey + ".step");
    }

    public List<String> tips(String helpKey) {
        return numbered("help." + helpKey + ".tip");
    }

    private List<String> numbered(String prefix) {
        List<String> items = new ArrayList<>();
        for (int i = 1; i <= MAX_ITEMS; i++) {
            String key = prefix + i;
            String text = localeBean.getMsg(key);
            if (text == null || text.isBlank() || text.equals(key)) {
                break;
            }
            items.add(text);
        }
        return items;
    }
}
