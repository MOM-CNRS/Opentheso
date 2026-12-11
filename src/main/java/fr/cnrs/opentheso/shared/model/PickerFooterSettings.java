package fr.cnrs.opentheso.shared.model;

import java.util.List;

public record PickerFooterSettings(
        String brandLabel,
        String brandUrl,
        boolean customImage,
        long imageVersion,
        List<PickerFooterLink> links,
        InstanceMark defaultMark
) {
    /** Logo d'origine : ministère. */
    public PickerFooterSettings(String brandLabel, String brandUrl, boolean customImage, long imageVersion,
                                List<PickerFooterLink> links) {
        this(brandLabel, brandUrl, customImage, imageVersion, links, InstanceMark.MINISTERE);
    }
}
