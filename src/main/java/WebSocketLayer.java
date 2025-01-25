import javax.websocket.*;
import java.net.URI;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;

public class WebSocketLayer {
    private static final CountDownLatch latch = new CountDownLatch(1);
    protected static final String DEVICEID = "device-123";
//    private static final String IPWS = "172.16.42.2";
    private static final String IPWS = "37.46.18.158";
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