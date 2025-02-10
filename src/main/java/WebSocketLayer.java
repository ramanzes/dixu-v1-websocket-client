import javax.websocket.*;
import java.net.URI;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;

public class WebSocketLayer {
    private static final CountDownLatch latch = new CountDownLatch(1);
    protected static final String DEVICEID = "device-123";
    private static final String IPWS = "172.16.42.2";
//    private static final String IPWS = "37.46.18.158";
    private static final String PORTWS = "8080";

    protected static final String LOCALWEBPORT ="80";
    protected static final String LOCALWEBPORTSSL ="443";
//для логов, которые нужно только в режиме debug
    public static final boolean DEBUG = true;


    private BusinessLogicLayer businessLogicLayer;

    public WebSocketLayer() {
        this.businessLogicLayer = new BusinessLogicLayer();
    }

    public static class CustomConfigurator extends ClientEndpointConfig.Configurator {
        @Override
        public void beforeRequest(Map<String, List<String>> headers) {
            headers.put("X-Device-Id", Collections.singletonList(DEVICEID));
        }
    }

    public void connect() {
        try {
            WebSocketContainer container = ContainerProvider.getWebSocketContainer();

            ClientEndpointConfig config = ClientEndpointConfig.Builder.create()
                    .configurator(new CustomConfigurator())
                    .build();

            container.connectToServer(new Endpoint() {
                @Override
                public void onOpen(Session session, EndpointConfig config) {
                    businessLogicLayer.onOpen(session);

                    session.addMessageHandler(new MessageHandler.Whole<String>() {
                        @Override
                        public void onMessage(String message) {
                            businessLogicLayer.onMessage(message, session);
                        }
                    });

                    UtilsLayer.logClient("(session.getOpenSessions()"+session.getOpenSessions().toString(),true);

                }

                // Если серверная часть закрывает соединение с указанным кодом закрытия
//                @Override
//                public void onClose(Session session, CloseReason closeReason) {
//                    if (closeReason.getCloseCode() == CloseReason.CloseCodes.CLOSED_ABNORMALLY) {
//                        UtilsLayer.logClient("Connection closed abnormally");
//                    } else if (closeReason.getCloseCode().getCode() == 4000) {
//                        UtilsLayer.logClient("Device already connected: " + closeReason.getReasonPhrase());
//                    }
//                    businessLogicLayer.onClose(session);
////                    latch.countDown();
//                }
                @Override
                public void onClose(Session session, CloseReason closeReason) {
                    int code = closeReason.getCloseCode().getCode();
                    String reason = closeReason.getReasonPhrase();

//                    businessLogicLayer.handleConnectionClose(code, reason);

                    // Специфичная обработка для кода 4000
                    if (code == 4000) {
                        UtilsLayer.logClient("FATAL: Device already connected. Stop reconnection attempts!");
                        UtilsLayer.logClient("Device ID "+DEVICEID+" Conflict"+" This device is already connected elsewhere");
                    }

                    // Переподключение только для некритичных ошибок
                    if (code != 4000 && code != 1008) {
                        UtilsLayer.logClient(" соединение закрыто "+reason);
                    }
                }

            }, config, new URI("ws://" + IPWS + ":" + PORTWS + "/ws?deviceId=" + DEVICEID));

            latch.await();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void main(String[] args) {
        WebSocketLayer webSocketLayer = new WebSocketLayer();
        webSocketLayer.connect();
    }
}