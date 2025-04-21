package repository;

import utils.UtilsLayer;
import utils.exceptions.MyOtherExceptions;
import websocket.WebSocketInputStream;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;


//класс для отслеживания какому именно пользователю по его id (HTTP - JVM) сессии принадлежат запросы
//каждый запрос записывается в мапу где ключом является id запроса, а значением id сессии

//!!! при этом сами http-сессии между браузером пользователя и локальным веб-сервером устройства проксируются как и обычно в куках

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


    /**
     * Получает карту потоков для сессии без создания новой карты
     * @param sessionId идентификатор сессии
     * @return карта потоков для данной сессии или null, если такой сессии нет
     */
    public ConcurrentHashMap<String, WebSocketInputStream> getStreamMapForSession(String sessionId) {
        if (sessionId == null) {
            return null;
        }
        return inputSessionStreamMap.get(sessionId);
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
                UtilsLayer.logClient(" в этом запросе "+requestId+" нет входящего потока данных требующего освобождения "+e);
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





}
