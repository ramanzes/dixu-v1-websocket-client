package websocket;

import utils.UtilsLayer;

import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

public class WebSocketInputStream extends InputStream {
    private final BlockingQueue<byte[]> dataQueue = new LinkedBlockingQueue<>();
    private byte[] currentBuffer;
    private int currentBufferPosition;
    private boolean isClosed = false;
    private boolean allDataReceived = false; // Флаг, указывающий, что все данные были отправлены в поток
    private final CountDownLatch completionLatch = new CountDownLatch(1); // Сигнализирует завершение обработки

    /**
     * Помечает, что все данные были получены, но оставляет поток открытым для чтения.
     */
    public void markAllDataReceived() {
        this.allDataReceived = true;
        // Добавляем пустой массив, чтобы сигнализировать, что больше данных не будет
        dataQueue.add(new byte[0]);
    }

    /**
     * Ожидает завершения обработки потока перед очисткой.
     */
    public void awaitProcessingComplete(long timeout, TimeUnit unit) throws InterruptedException {
        completionLatch.await(timeout, unit);
    }

    /**
     * Сигнализирует, что обработка этого потока завершена.
     */
    public void signalProcessingComplete() {
        completionLatch.countDown();
    }

    @Override
    public int read() throws IOException {
        if (isClosed) {
            return -1; // Поток закрыт
        }

        // Если текущий буфер пуст или закончился, берем следующий
        if (currentBuffer == null || currentBufferPosition >= currentBuffer.length) {
            try {
                currentBuffer = dataQueue.take(); // Блокируемся, пока не появятся данные
                // Если получен пустой буфер и все данные получены, завершаем чтение
                if (currentBuffer.length == 0 && allDataReceived) {
                    return -1;
                }
                currentBufferPosition = 0;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("Поток прерван во время ожидания данных", e);
            }
        }

        // Возвращаем следующий байт из текущего буфера
        return currentBuffer[currentBufferPosition++] & 0xFF;
    }

//    @Override
//    public int read(byte[] b, int off, int len) throws IOException {
//        if (isClosed) {
//            return -1; // Поток закрыт
//        }
//
//        int bytesRead = 0;
//        //внимание на этот цикл, не получится ли цикл в цикле в fetchResourceFromLocalServer
////        while (bytesRead < len) {
//            if (currentBuffer == null || currentBufferPosition >= currentBuffer.length) {
//                try {
//                    currentBuffer = dataQueue.take(); // Блокируемся, пока не появятся данные
//                    // Если получен пустой буфер и все данные получены, завершаем чтение
//                    if (currentBuffer.length == 0 && allDataReceived) {
//                        return bytesRead == 0 ? -1 : bytesRead;
//                    }
//                    currentBufferPosition = 0;
//                } catch (InterruptedException e) {
//                    Thread.currentThread().interrupt();
//                    throw new IOException("Поток прерван во время ожидания данных", e);
//                }
////            }
//
//            int bytesToCopy = Math.min(len - bytesRead, currentBuffer.length - currentBufferPosition);
//            System.arraycopy(currentBuffer, currentBufferPosition, b, off + bytesRead, bytesToCopy);
//            currentBufferPosition += bytesToCopy;
//            bytesRead += bytesToCopy;
////            UtilsLayer.logClient("Read " + bytesToCopy + " bytes from the stream");
//        }
//
//        return bytesRead;
//    }
//

    /**
     * Чтение данных из потока с дополнительной логикой.
     *
     * @param b Буфер для записи данных.
     * @return Количество прочитанных байтов или -1, если поток завершен.
     * @throws IOException Если произошла ошибка при чтении.
     */
    public int myread(byte[] b) throws IOException {
        if (isClosed) {
            return -1; // Поток закрыт
        }

        // Если текущий буфер пуст или закончился, берем следующий
        if (currentBuffer == null || currentBufferPosition >= currentBuffer.length) {
            try {
                currentBuffer = dataQueue.take(); // Блокируемся, пока не появятся данные
                // Если получен пустой буфер и все данные получены, завершаем чтение
                if (currentBuffer.length == 0 && allDataReceived) {
                    return -1;
                }
                currentBufferPosition = 0;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("Поток прерван во время ожидания данных", e);
            }
        }

        // Копируем данные из текущего буфера в целевой массив
        int bytesToCopy = Math.min(b.length, currentBuffer.length - currentBufferPosition);
        System.arraycopy(currentBuffer, currentBufferPosition, b, 0, bytesToCopy);
        currentBufferPosition += bytesToCopy;


        // Логируем количество прочитанных байт
        UtilsLayer.logClient("Read " + bytesToCopy + " bytes from the stream");

        return bytesToCopy;
    }

    @Override
    public void close() {
        isClosed = true;
        dataQueue.clear(); // Очищаем очередь при закрытии потока
    }

    /**
     * Добавляет данные в поток.
     *
     * @param data Данные для добавления.
     */
    public void addData(byte[] data) {
        if (!isClosed) {
            dataQueue.add(data);
//            UtilsLayer.logClient("Added " + data.length + " bytes to the stream");
        }
    }
}