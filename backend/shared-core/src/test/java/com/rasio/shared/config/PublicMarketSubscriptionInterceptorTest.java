package com.rasio.shared.config;

import org.junit.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;

import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

public class PublicMarketSubscriptionInterceptorTest {
    private static Message<byte[]> frame(StompCommand command, String destination) {
        StompHeaderAccessor headers = StompHeaderAccessor.create(command);
        if (destination != null) headers.setDestination(destination);
        return MessageBuilder.createMessage(new byte[0], headers.getMessageHeaders());
    }

    @Test
    public void acceptsOnlyPublicSubscriptionDestinationsAndNoClientMessages() {
        for (String market : new String[] {"market", "swap"}) {
            PublicMarketSubscriptionInterceptor guard = new PublicMarketSubscriptionInterceptor(market);
            String base = "/topic/" + market;
            for (String suffix : new String[] {"/thumb", "/trade/BTC/USDT", "/trade-plate/ETH/USDT", "/kline/XAU/USDT"}) {
                Message<?> subscription = frame(StompCommand.SUBSCRIBE, base + suffix);
                assertSame(subscription, guard.preSend(subscription, null));
            }
            assertNull(guard.preSend(frame(StompCommand.SUBSCRIBE, base + "/private"), null));
            assertNull(guard.preSend(frame(StompCommand.SEND, base + "/thumb"), null));
        }
    }
}
