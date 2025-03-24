package repository;

import config.MyConfig;
import utils.UtilsLayer;

import javax.websocket.Session;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public class ThisDevice {
    // Статическое поле для хранения единственного экземпляра класса
    private static ThisDevice instance;

    //эта мапа, где ключ будет id сессии пользовательского браузера, и поддерживает ли локальный сервер на клиенте, его методы сжатия
    private Map<String,Boolean> locServWithCompress = new HashMap<>();

    //какие методы сжатия поддерживаются локальным сервером на основе запроса с браузера пользвателя
    private Map<String,Set<String>> userMethodCompress = new HashMap<>();

    private ThisDevice device = ThisDevice.getInstance();

    public ThisDevice getDevice() {
        return this.device;
    }
    // ID устройства определяется в конфиге программы
    final private String id = UtilsLayer.MY_CONFIG.getDEVICEID();
    // Сессия, которая может быть установлена позже
//    private Session session;
    // Поддерживается ли сжатие на локальном сервере
    private Boolean localservWithCompress = false;
    // Методы сжатия
    private Set<String> methodCompress = null;

    // Приватный конструктор
    private ThisDevice() {
        // Инициализация устройства
    }

    // Статический метод для получения экземпляра класса
    public static ThisDevice getInstance() {
        if (instance == null) {
            instance = new ThisDevice();
        }
        return instance;
    }

//    // Метод для установки сессии
//    public void setSession(Session session) {
//        this.session = session;
//    }
//
    // Метод для установки методов сжатия
    public void setMethodCompress(Set<String> methodCompress) {
        if (methodCompress != null && !methodCompress.isEmpty()) {
            this.methodCompress = methodCompress;
        }
    }

    // Геттеры
    public String getId() {
        return id;
    }

//    public Session getSession() {
//        return session;
//    }

    public Boolean getLocalservWithCompress() {
       return this.localservWithCompress = !getMethodCompress().isEmpty();
    }

    public Set<String> getMethodCompress() {
        return methodCompress;
    }
}