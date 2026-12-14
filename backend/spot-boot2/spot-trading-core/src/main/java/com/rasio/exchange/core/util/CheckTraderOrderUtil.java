package com.rasio.exchange.core.util;

import com.rasio.exchange.core.entity.ExchangeOrder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

/**
 * @description: CheckTraderOrderUtil
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @create: 2019/04/28 09:27
 */
@Slf4j
public class CheckTraderOrderUtil {

    /**
     * Periksa apakah order ada di mesin pencocokan
     * @param order
     * @return
     */
    public static boolean isExchangeOrderExist(ExchangeOrder order, RestTemplate restTemplate) {
        try {
            String serviceName = "SERVICE-EXCHANGE-TRADE";
            String url = "http://" + serviceName + "/monitor/order?symbol=" + order.getSymbol() + "&orderId=" + order.getOrderId() + "&direction=" + order.getDirection() + "&type=" + order.getType();
            ResponseEntity<ExchangeOrder> result = restTemplate.getForEntity(url, ExchangeOrder.class);
            log.info("Hasil kueri mesin pencocokan result={}",result);
            if (result.getStatusCode().value() == 200) {
                ExchangeOrder remoteOrder = result.getBody();
                if (remoteOrder == null) {
                    return false;
                }else {
                    return true;
                }
            }else {
                return false;
            }
        } catch (Exception e) {
            log.info("Kueri mesin pencocokan gagal ERROR={}", e);
            return false;
        }
    }


    public static boolean isWaitingOrderExist(ExchangeOrder order, RestTemplate restTemplate) {
        try {
            String serviceName = "BITRADE-MARKET";
            String url = "http://" + serviceName + "/market/find/waiting?symbol=" + order.getSymbol() + "&orderId=" + order.getOrderId() + "&direction=" + order.getDirection() ;
            ResponseEntity<ExchangeOrder> result = restTemplate.getForEntity(url, ExchangeOrder.class);
            log.info("Hasil kueri mesin pencocokan take profit/stop loss result={}",result);
            if (result.getStatusCode().value() == 200) {
                ExchangeOrder remoteOrder = result.getBody();
                if (remoteOrder == null) {
                    return false;
                }else {
                    return true;
                }
            }else {
                return false;
            }
        } catch (Exception e) {
            log.info("Kueri mesin pencocokan gagal ERROR={}", e);
            return false;
        }
    }

}
