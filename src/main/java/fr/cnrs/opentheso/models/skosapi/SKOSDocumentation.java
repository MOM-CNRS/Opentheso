package fr.cnrs.opentheso.models.skosapi;

import lombok.Data;


@Data
public class SKOSDocumentation implements SKOSProperty{

	private String text;
	private String language;
	private int property;
	/** Source de la note (référence ou URI), exportée en note structurée {@code rdf:value} + {@code dcterms:source}. */
	private String source;
	/** Dates de création et de modification de la note (table {@code note}), exportées dans la note structurée. */
	private java.util.Date created;
	private java.util.Date modified;
	
	public SKOSDocumentation(String text, String lang, int prop) throws Exception{
		if(30 <=prop && prop <= 36){
			this.text = text;
			this.language = lang;
			this.property = prop;
		}
		else{
			throw new Exception("Erreur : cette propriété n'est pas valide pour la documentation " + text);
		}
	}
	
	public String toString(){
		String propertyName = new String();
		String xmlTag;
		switch(property){
			case SKOSProperty.DEFINITION :
				propertyName = "definition";
				break;
			case SKOSProperty.SCOPE_NOTE :
				propertyName = "scopeNote";
				break;
			case SKOSProperty.EXAMPLE :
				propertyName = "example";
				break;
			case SKOSProperty.HISTORY_NOTE :
				propertyName = "historyNote";
				break;
			case SKOSProperty.EDITORIAL_NOTE :
				propertyName = "editorialNote";
				break;
			case SKOSProperty.CHANGE_NOTE :
				propertyName = "changeNote";
				break;
			default:
				break;
		}
		xmlTag = "<skos:"+propertyName+" xml:lang=\""+language+"\">"+text+"</skos:"+propertyName+">\n";
		return xmlTag;
	}
}
