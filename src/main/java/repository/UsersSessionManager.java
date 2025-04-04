package repository;

import utils.UtilsLayer;
import utils.exceptions.MyOtherExceptions;
import websocket.WebSocketInputStream;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;


//класс для отслеживания какому именно пользователю по его id сессии принадлежат запросы
public class UsersSessionManager {
    private ConcurrentHashMap<String, Set<String>> sessionMap; // Хранит sessionId и соответствующие requestId
    private ConcurrentHashMap<String, String> requestToSessionMap; // Хранит соответствие requestId и sessionId

    private static UsersSessionManager instance;

    // Статический метод для получения экземпляра класса
    public static UsersSessionManager getInstance() {
        if (instance == null) {
            instance = new UsersSessionManager();
        }
        return instance;
    }


    // хранилище потоков для каждого запроса в основном используется в POST когда с запросом приходит и тело
    //если запросов будет миллионы... лучше разграничить и по idsession
    private final ConcurrentHashMap<String,ConcurrentHashMap <String, WebSocketInputStream>> inputSessionStreamMap = new ConcurrentHashMap<>();

    //по idSession храним данные в объекте по этой сессии
    private ConcurrentHashMap<String, UserSession> usersSessionMap = new ConcurrentHashMap<>();

    private ConcurrentHashMap<String, UserSession> getUsersSessionMap() {
        return usersSessionMap;
    }

    protected UserSession getUserSessionBySessionId(String sessionId){
        return getUsersSessionMap().get(sessionId);
    }

    public UserSession getUserSessionByRequestId(String requestId){
        return getUserSessionBySessionId(getSessionIdByRequestId(requestId));
    }

    private UsersSessionManager() {
        sessionMap = new ConcurrentHashMap<>();
        requestToSessionMap = new ConcurrentHashMap<>();
    }

    // Добавление requestId к сессии
    public void addRequestToSession(String idSession, String requestId) {
        sessionMap.computeIfAbsent(idSession, k -> new HashSet<>()).add(requestId);
        requestToSessionMap.put(requestId, idSession); // Сохраняем соответствие requestId и sessionId
        usersSessionMap.put(idSession,new UserSession(idSession));
    }



    // Удаление requestId из сессии
    // !!! ?? подумать зачем мне вообще очередь запросов если я каждый раз работаю с одним запросом? но для каждой сессии...
    public void removeRequestFromSession(String requestId) {



        String sessionId = getSessionIdByRequestId(requestId);
        Set<String> requestIds = sessionMap.get(sessionId);
        ConcurrentHashMap<String,WebSocketInputStream> thisInputStream = inputSessionStreamMap.get(sessionId);
        if (requestIds != null) {
            requestIds.remove(requestId);
            requestToSessionMap.remove(requestId); // Удаляем соответствие requestId и sessionId
            // Если множество пустое, можно удалить сессию
            if (requestIds.isEmpty()) {
                sessionMap.remove(sessionId);
            }

//            //КОГДА МОЖНО УДАЛЯТЬ ПОТОК ИЗ ОЧЕРЕДИ?
//            if (!thisInputStream.isEmpty())
            try{
               thisInputStream.remove(requestId);
            }catch (RuntimeException e){
                UtilsLayer.logClient(" ошибки при освобождении данных о потоке "+e);
            }

        }
    }

    // Получение всех requestId для данной сессии
    public Set<String> getRequestsForSession(String idSession) {
        return sessionMap.getOrDefault(idSession, new HashSet<>());
    }

    // Проверка, содержится ли requestId в сессии
    public boolean containsRequestInSession(String idSession, String requestId) {
        Set<String> requestIds = sessionMap.get(idSession);
        return requestIds != null && requestIds.contains(requestId);
    }

    // Получение sessionId по requestId
    public String getSessionIdByRequestId(String requestId) {
        return requestToSessionMap.get(requestId);
    }





    // Метод для создания или получения созданного ранее потока InputStream по requestId
    public WebSocketInputStream createOrGetInputStream(String requestId) {
        String sessionId = getSessionIdByRequestId(requestId);

        WebSocketInputStream inputStream = null;
        try {
            if (inputSessionStreamMap.size()>0) inputStream = inputSessionStreamMap.get(sessionId).get(requestId);
        }catch (MyOtherExceptions e){
            UtilsLayer.logClient(""+e);
        }

        if (inputStream==null) {
            inputStream = new WebSocketInputStream();

            ConcurrentHashMap <String,WebSocketInputStream> tempMap = new ConcurrentHashMap<>();

            tempMap.put(requestId,inputStream);

            inputSessionStreamMap.put(sessionId,tempMap);
        }
        return inputStream;
    }






    public class UserSession {
        private final String id;

        //флаг показывающий были ли уже установлены изменения параметров сжатия для этой сессии
        //т.к. этот параметр будет влиять на логику приложения, нужно продумать когда и при каких обстоятельств этот флаг будет сброшен
        //для случая когда локальный сервер на устройстве например обновил свой бэкэнд, а сессия между прокси и пользователем всё та же...

        private boolean itIsHasChange = false;

        public boolean isItIsHasChange() {
            return itIsHasChange;
        }

        //поддерживает ли локальный сервер, такие как у пользовательского клиента, методы сжатия
        private boolean locServWithCompress = false;

        //какие именно методы сжатия поддерживаются локальным сервером на основе запроса с браузера пользвателя
        private Set<String> userMethodCompress = new HashSet<>();


        public UserSession(String id) {
            this.id = id;
        }

        private void setItIsHasChange(){
            this.itIsHasChange=true;
        }

        //когда это можно и нужно будет сбросить?
        private void resetItIsHasChange(){
            this.itIsHasChange=false;
        }

        public void setLocServWithCompress( Boolean locServWithCompress) {
            this.locServWithCompress = locServWithCompress;
            setItIsHasChange();
        }

        public void setUserMethodCompress(Set<String> userMethodCompress) {
            this.userMethodCompress = userMethodCompress;
            setItIsHasChange();
        }

        public String getId() {
            return id;
        }

        public Boolean getLocServWithCompress() {
            return locServWithCompress;
        }

        public Set<String> getUserMethodCompress() {
            return userMethodCompress;
        }
    }


}
