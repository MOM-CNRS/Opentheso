package fr.cnrs.opentheso.graph.exception;

import fr.cnrs.opentheso.shared.ui.I18n;
public class GraphViewNotFoundException extends RuntimeException {

    public GraphViewNotFoundException(int viewId) {
        super(I18n.tr("java.svc.vueGrapheIntrouvable", viewId));
    }
}
