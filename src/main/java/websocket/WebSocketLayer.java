package websocket;

import services.BusinessLogicLayer;
import utils.UtilsLayer;

import javax.websocket.*;
import java.io.IOException;
import java.net.URI;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import javax.net.ssl.*;
import java.security.cert.X509Certificate;

public class WebSocketLayer {
    private static final CountDownLatch latch = new CountDownLatch(1);
    public static final boolean DEBUG = true;
    private BusinessLogicLayer businessLogicLayer;

    public WebSocketLayer() {
        this.businessLogicLayer = new BusinessLogicLayer();
    }

    // Custom configurator that adds authentication headers
    public static class CustomConfigurator extends ClientEndpointConfig.Configurator {
        @Override
        public void beforeRequest(Map<String, List<String>> headers) {
            // Add device ID
            headers.put("X-Device-Id", Collections.singletonList(UtilsLayer.MY_CONFIG.getDEVICEID()));

            // Add authentication token
            String authToken = UtilsLayer.MY_CONFIG.getAUTH_TOKEN();
            if (authToken != null && !authToken.isEmpty()) {
                headers.put("Authorization", Collections.singletonList("Bearer " + authToken));
            }
        }
    }

    public void connect() {
        try {
            WebSocketContainer container = ContainerProvider.getWebSocketContainer();
            ClientEndpointConfig config = ClientEndpointConfig.Builder.create()
                    .configurator(new CustomConfigurator())
                    .build();

            // Build connection URL with deviceId
            String baseUrl = "wss://" + UtilsLayer.MY_CONFIG.getIPWS() + ":" +
                    UtilsLayer.MY_CONFIG.getPORTWS() + "/ws?deviceId="+ UtilsLayer.MY_CONFIG.getDEVICEID();

            //            }, config, new URI("wss://" + UtilsLayer.MY_CONFIG.getIPWS()   + ":" + UtilsLayer.MY_CONFIG.getPORTWS() + "/ws?deviceId=" + UtilsLayer.MY_CONFIG.getDEVICEID()));

            String deviceId = UtilsLayer.MY_CONFIG.getDEVICEID();

            // Decide whether to send token in URL or headers (headers preferred, URL as fallback)
            URI uri;
//            if (UtilsLayer.MY_CONFIG.isSEND_TOKEN_IN_URL()) {
                // Include token in URL (less secure but sometimes necessary)
                String authToken = UtilsLayer.MY_CONFIG.getAUTH_TOKEN();
                uri = new URI(baseUrl + "&token=" + authToken);
//            } else {
                // Token will be sent in headers (more secure)
//                uri = new URI(baseUrl + "?deviceId=" + deviceId);
//            }

            container.connectToServer(new Endpoint() {
                @Override
                public void onOpen(Session session, EndpointConfig config) {
                    businessLogicLayer.onOpen(session);

                    session.addMessageHandler(new MessageHandler.Whole<String>() {
                        @Override
                        public void onMessage(String message) {
                            try {
                                businessLogicLayer.onMessage(message, session);
                            } catch (IOException e) {
                                throw new RuntimeException(e);
                            }
                        }
                    });

                    // Handler for binary messages
                    session.addMessageHandler(new MessageHandler.Partial<byte[]>() {
                        @Override
                        public void onMessage(byte[] partialMessage, boolean last) {
                            if(last){
                                System.out.println("last true");
                            }
                            try {
                                businessLogicLayer.onBinaryMessage(partialMessage, session, last);
                            } catch (IOException e) {
                                throw new RuntimeException(e);
                            }
                        }
                    });
                }

                @Override
                public void onClose(Session session, CloseReason closeReason) {
                    int code = closeReason.getCloseCode().getCode();
                    String reason = closeReason.getReasonPhrase();

                    // Handle specific close codes
                    if (code == 4000) {
                        UtilsLayer.logClient("FATAL: Device already connected. Stop reconnection attempts!");
                        UtilsLayer.logClient("Device ID [" + UtilsLayer.MY_CONFIG.getDEVICEID() + "] Conflict" +
                                " This device is already connected elsewhere");
                    } else if (code == 4001) {
                        UtilsLayer.logClient("FATAL: Authentication failed. Invalid token!");
                        // Could trigger token refresh or request new token here
                    } else if (code == 4002) {
                        UtilsLayer.logClient("FATAL: Missing device ID!");
                    } else if (code != 1008) {
                        UtilsLayer.logClient("Connection closed: " + reason);
                        // Reconnection logic for non-critical errors
                    }
                }

                @Override
                public void onError(Session session, Throwable throwable) {
                    UtilsLayer.logClient("Connection error: " + throwable.getMessage());
                    throwable.printStackTrace();
                }
            }, config, uri);

            latch.await();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public void disableSSLCertificateChecking() {
        try {
            // Создаем TrustManager, который принимает любой сертификат
            TrustManager[] trustAllCerts = new TrustManager[]{
                    new X509TrustManager() {
                        public X509Certificate[] getAcceptedIssuers() {
                            return null;
                        }
                        public void checkClientTrusted(X509Certificate[] certs, String authType) {}
                        public void checkServerTrusted(X509Certificate[] certs, String authType) {}
                    }
            };
            // Устанавливаем TrustManager
            SSLContext sc = SSLContext.getInstance("TLS");
            sc.init(null, trustAllCerts, new java.security.SecureRandom());
            HttpsURLConnection.setDefaultSSLSocketFactory(sc.getSocketFactory());
            // Отключаем проверку хоста
            HostnameVerifier allHostsValid = (hostname, session) -> true;
            HttpsURLConnection.setDefaultHostnameVerifier(allHostsValid);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void main(String[] args) {
        WebSocketLayer webSocketLayer = new WebSocketLayer();
        webSocketLayer.connect();
    }
}


//package websocket;
//
//import services.BusinessLogicLayer;
//import utils.UtilsLayer;
//
//import javax.websocket.*;
//import java.io.IOException;
//import java.net.URI;
//import java.util.Collections;
//import java.util.List;
//import java.util.Map;
//import java.util.concurrent.CountDownLatch;
//
//import javax.net.ssl.*;
//import java.security.cert.X509Certificate;
//
//public class WebSocketLayer {
//    private static final CountDownLatch latch = new CountDownLatch(1);
//
////для логов, которые нужно только в режиме debug
//    public static final boolean DEBUG = true;
//
//    private BusinessLogicLayer businessLogicLayer;
//
//    public WebSocketLayer() {
//        this.businessLogicLayer = new BusinessLogicLayer();
//    }
//
//    public static class CustomConfigurator extends ClientEndpointConfig.Configurator {
//        @Override
//        public void beforeRequest(Map<String, List<String>> headers) {
//            headers.put("X-Device-Id", Collections.singletonList(UtilsLayer.MY_CONFIG.getDEVICEID()));
//            // Add authentication token
//            String authToken = UtilsLayer.MY_CONFIG.getAUTH_TOKEN();
//            if (authToken != null && !authToken.isEmpty()) {
//                headers.put("Authorization", Collections.singletonList("Bearer " + authToken));
//            }
//        }
//    }
//
//    public void connect() {
//        try {
//            WebSocketContainer container = ContainerProvider.getWebSocketContainer();
//
//            ClientEndpointConfig config = ClientEndpointConfig.Builder.create()
//                    .configurator(new CustomConfigurator())
//                    .build();
//
//
////            disableSSLCertificateChecking();
//
//            container.connectToServer(new Endpoint() {
//                @Override
//                public void onOpen(Session session, EndpointConfig config) {
//                    businessLogicLayer.onOpen(session);
//
//                    session.addMessageHandler(new MessageHandler.Whole<String>() {
//                        @Override
//                        public void onMessage(String message) {
//                            try {
//                                businessLogicLayer.onMessage(message, session);
//                            } catch (IOException e) {
//                                throw new RuntimeException(e);
//                            }
//                        }
//                    });
//
//
////                    utils.UtilsLayer.logClient("session.getId()=["+session.getId().toString()+"]",true);
//
//                    // Обработчик для бинарных сообщений (актульно для post зарпосов? остальноe отправляется только заголовки)
//                    session.addMessageHandler(new MessageHandler.Partial<byte[]>() {
//                        @Override
//                        public void onMessage(byte[] partialMessage, boolean last) {
//                                if(last){
//                                    System.out.println("last true");
//                                }
//                            // Здесь вызывается onBinaryMessage
//                            try {
//
//                                businessLogicLayer.onBinaryMessage(partialMessage, session, last);
//                            } catch (IOException e) {
//                                throw new RuntimeException(e);
//                            }
//                        }
//                    });
//                }
//
//                // Если серверная часть закрывает соединение с указанным кодом закрытия
//                @Override
//                public void onClose(Session session, CloseReason closeReason) {
//                    int code = closeReason.getCloseCode().getCode();
//                    String reason = closeReason.getReasonPhrase();
//
////                    businessLogicLayer.handleConnectionClose(code, reason);
//
//                    // Специфичная обработка для кода 4000
//                    if (code == 4000) {
//                        UtilsLayer.logClient("FATAL: Device already connected. Stop reconnection attempts!");
//                        UtilsLayer.logClient("Device ID ["+ UtilsLayer.MY_CONFIG.getDEVICEID()+"] Conflict"+" This device is already connected elsewhere");
//                    }
//
//                    // Переподключение только для некритичных ошибок
//                    if (code != 4000 && code != 1008) {
//                        UtilsLayer.logClient(" соединение закрыто "+reason);
//                    }
//                }
//
//            }, config, new URI("wss://" + UtilsLayer.MY_CONFIG.getIPWS()   + ":" + UtilsLayer.MY_CONFIG.getPORTWS() + "/ws?deviceId=" + UtilsLayer.MY_CONFIG.getDEVICEID()));
//
//            latch.await();
//        } catch (Exception e) {
//            e.printStackTrace();
//        }
//    }
//
//
//
//
//
////Отключение проверки сертификатов (для тестирования)
////    Использование:
////    Вызовите метод disableSSLCertificateChecking() перед установкой соединения:
//    public void disableSSLCertificateChecking() {
//    try {
//        // Создаем TrustManager, который принимает любой сертификат
//        TrustManager[] trustAllCerts = new TrustManager[]{
//                new X509TrustManager() {
//                    public X509Certificate[] getAcceptedIssuers() {
//                        return null;
//                    }
//                    public void checkClientTrusted(X509Certificate[] certs, String authType) {}
//                    public void checkServerTrusted(X509Certificate[] certs, String authType) {}
//                }
//        };
//
//        // Устанавливаем TrustManager
//        SSLContext sc = SSLContext.getInstance("TLS");
//        sc.init(null, trustAllCerts, new java.security.SecureRandom());
//        HttpsURLConnection.setDefaultSSLSocketFactory(sc.getSocketFactory());
//
//        // Отключаем проверку хоста
//        HostnameVerifier allHostsValid = (hostname, session) -> true;
//        HttpsURLConnection.setDefaultHostnameVerifier(allHostsValid);
//    } catch (Exception e) {
//        e.printStackTrace();
//    }
//}
//
//
//
//
//    public static void main(String[] args) {
//        WebSocketLayer webSocketLayer = new WebSocketLayer();
//        webSocketLayer.connect();
//    }
//}