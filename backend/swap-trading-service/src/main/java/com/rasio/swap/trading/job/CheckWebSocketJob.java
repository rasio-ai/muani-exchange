package com.rasio.swap.trading.job;

import com.rasio.swap.trading.util.WebSocketConnectionManage;
import org.java_websocket.enums.ReadyState;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class CheckWebSocketJob {
    /**
     * Periksa setiap 10 detik dan sambungkan kembali
     */
    @Scheduled(cron = "*/10 * * * * *")
    public void checkWebSocket(){
        if(WebSocketConnectionManage.getWebSocket() != null && !WebSocketConnectionManage.getWebSocket().getReadyState().equals(ReadyState.OPEN)) {
            WebSocketConnectionManage.getWebSocket().reconnect();
        }
    }
}
