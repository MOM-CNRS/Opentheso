package fr.cnrs.opentheso.concept.write.ui;

import lombok.Getter;
import lombok.Setter;

import java.io.Serializable;

@Getter
@Setter
public class GpsEditRow implements Serializable {

    private String latitude;
    private String longitude;
    /** Partie de la géométrie (une ligne, un polygone, un ensemble de points). */
    private int part;
    /** point, line, polygon ; vide pour une donnée historique (forme déduite des points). */
    private String shape;

    public GpsEditRow() {
        this("", "");
    }

    public GpsEditRow(String latitude, String longitude) {
        this(latitude, longitude, 0, "");
    }

    public GpsEditRow(String latitude, String longitude, int part, String shape) {
        this.latitude = latitude;
        this.longitude = longitude;
        this.part = part;
        this.shape = shape == null ? "" : shape;
    }
}
