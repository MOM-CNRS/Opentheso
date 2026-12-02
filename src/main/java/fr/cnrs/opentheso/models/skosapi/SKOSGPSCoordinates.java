/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package fr.cnrs.opentheso.models.skosapi;

import lombok.Data;
import lombok.NoArgsConstructor;

/**
 *
 * @author Quincy
 */
@Data
@NoArgsConstructor
public class SKOSGPSCoordinates {
    
    String lat;
    String lon;
    /** Numéro de la partie (une ligne, un polygone ou un ensemble de points) ; 0 pour une géométrie simple. */
    int part;
    /** Forme de la partie ({@link fr.cnrs.opentheso.shared.geo.GpsShape}) ; null pour une donnée historique. */
    String shape;

    public SKOSGPSCoordinates(String lat, String lon, int part, String shape) {
        this.lat = lat;
        this.lon = lon;
        this.part = part;
        this.shape = shape;
    }

    public SKOSGPSCoordinates(String lat,String lon) {
        this.lat = lat;
        this.lon = lon;
    }
    
    public SKOSGPSCoordinates(double lat,double lon) {
        try{
            this.lat = Double.toString(lat);
            this.lon = Double.toString(lon);
        }catch(Exception e){}
    }


    @Override
    public String toString() {
        return lat + " " + lon;
    }
}
