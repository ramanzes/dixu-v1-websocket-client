package repository;

import config.MyConfig;
import utils.UtilsLayer;

import javax.websocket.Session;
import java.util.Set;

public class ThisDevice {
    //id у нас определяется в конфиге программы
    final private String id = UtilsLayer.MY_CONFIG.getDEVICEID();
    final private Session session;
    //поддерживается ли сжатие на локальном сервере. устанавливается при определении методов сжатия в setMethodCompress
    private Boolean localservWithCompress = false;
    private Set<String> methodCompress = null;

    public ThisDevice (Session session) {
        this.session = session;
    }

    private void setLocalservWithCompress(Boolean localservWithCompress) {
        this.localservWithCompress = localservWithCompress;
    }

    public void setMethodCompress(Set <String> methodCompress) {
        //если методы были определены уже для устройства ранее в одном из запросов, то определенные методы не меняются для этой сессии
        if (!methodCompress.isEmpty()) {
            this.methodCompress = methodCompress;
            setLocalservWithCompress(!methodCompress.isEmpty());
        }
    }

    public String getId() {
        return id;
    }

    public Session getSession() {
        return session;
    }

    public Boolean getLocalservWithCompress() {
        return localservWithCompress;
    }

    public Set <String> getMethodCompress() {
        return methodCompress;
    }

    public ThisDevice(Session session, Boolean localservWithCompress, Set <String> methodCompress) {
        this.session = session;
        this.localservWithCompress = localservWithCompress;
        this.methodCompress = methodCompress;
    }



}

