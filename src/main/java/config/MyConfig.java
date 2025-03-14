package config;

import utils.exceptions.MyOtherExceptions;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Properties;

public class MyConfig {
    private String DEVICEID, IPWS, PORTWS, LOCALWEBPORT, LOCALWEBPORTSSL, LOCALHOSTURL;
    private boolean localhostSupportGzip;
    public boolean DEBUG = false;

    public String getDEVICEID() {
        return DEVICEID;
    }

    public String getIPWS() {
        return IPWS;
    }

    public String getPORTWS() {
        return PORTWS;
    }

    public String getLOCALWEBPORT() {
        return LOCALWEBPORT;
    }

    public String getLOCALWEBPORTSSL() {
        return LOCALWEBPORTSSL;
    }

    public String getLOCALHOSTURL() {
        return "http://" + LOCALHOSTURL + ":" + getLOCALWEBPORT();
    }

    public String getLOCALHOSTURLSSL() {
        return "https://" + LOCALHOSTURL + ":" + getLOCALWEBPORTSSL();
    }

    public boolean isLocalhostSupportGzip() {
        return this.localhostSupportGzip;
    }

    public MyConfig() {
        Properties properties = new Properties();
        try (InputStream input = MyConfig.class.getClassLoader().getResourceAsStream("config.properties")) {
            if (input == null) {
                throw new MyOtherExceptions("не заполнен файл конфигураций \"main.resources.config.properties\"");
            }
            properties.load(input);
            this.DEVICEID = properties.getProperty("DEVICEID");
            this.IPWS = properties.getProperty("IPWS");
            this.PORTWS = properties.getProperty("PORTWS");

            this.LOCALWEBPORT = properties.getProperty("LOCALWEBPORT");
            this.LOCALWEBPORTSSL = properties.getProperty("LOCALWEBPORTSSL");
            this.LOCALHOSTURL = properties.getProperty("LOCALHOSTURL");

            this.localhostSupportGzip = isGzipSupported(getLOCALHOSTURL());
            this.DEBUG= Boolean.parseBoolean(properties.getProperty("DEBUG"));

//            System.out.println("Application Name: " + appName);
//            System.out.println("Application Version: " + appVersion);
        } catch (IOException ex) {
            ex.printStackTrace();
        }


    }

    //проверить на Django сервере!!!!!!!!!!!!!!!!!! который точно поддерживает сжатие
    public boolean isGzipSupported(String serverUrl) {
        try {
            URL url = new URL(serverUrl);
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("GET");

            // Устанавливаем заголовок Accept-Encoding: gzip
            connection.setRequestProperty("Accept-Encoding", "gzip");

            // Отправляем запрос
            connection.connect();

            // Проверяем заголовок Content-Encoding в ответе
            String contentEncoding = connection.getHeaderField("Content-Encoding");
            if (contentEncoding != null && (
                    contentEncoding.toLowerCase().contains("gzip") ||
                    contentEncoding.toLowerCase().contains("zstd") ||
                    contentEncoding.toLowerCase().contains("br") ||
                    contentEncoding.toLowerCase().contains("deflate")
            )) {
                return true; // Сервер вернул сжатый ответ
            }

            // Дополнительно можно проверить, поддерживает ли сервер сжатие, даже если он не сжал ответ
            String acceptEncoding = connection.getHeaderField("Accept-Encoding");
            if (acceptEncoding != null && (
                acceptEncoding.toLowerCase().contains("gzip")||
                acceptEncoding.toLowerCase().contains("zstd")||
                acceptEncoding.toLowerCase().contains("br")||
                acceptEncoding.toLowerCase().contains("deflate")
            ))
            {
                return true; // Сервер поддерживает gzip, но не сжал ответ (например, данные слишком маленькие)
            }

        } catch (Exception e) {
            e.printStackTrace();
        }
        return false; // Сервер не поддерживает gzip или произошла ошибка
    }


}
