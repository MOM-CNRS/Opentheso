package fr.cnrs.opentheso.shared.model;

public record PickerHeaderSettings(
        boolean visible,
        String label,
        String url,
        boolean customImage,
        long imageVersion,
        InstanceMark defaultMark
) {
    /** Logo d'origine : ministère. */
    public PickerHeaderSettings(boolean visible, String label, String url, boolean customImage, long imageVersion) {
        this(visible, label, url, customImage, imageVersion, InstanceMark.MINISTERE);
    }
}
