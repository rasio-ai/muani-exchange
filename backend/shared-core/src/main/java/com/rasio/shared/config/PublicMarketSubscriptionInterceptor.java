package com.rasio.shared.config;

import java.util.regex.Pattern;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptorAdapter;
import org.springframework.messaging.support.MessageHeaderAccessor;

/** Browser market streams are public read-only subscriptions, never a write channel. */
public final class PublicMarketSubscriptionInterceptor extends ChannelInterceptorAdapter {
    private final Pattern destination;

    public PublicMarketSubscriptionInterceptor(String market) {
        if (!"market".equals(market) && !"swap".equals(market)) {
            throw new IllegalArgumentException("Unknown market feed namespace");
        }
        destination = Pattern.compile("/topic/" + market + "/(?:thumb|(?:trade|trade-plate|kline)/[A-Z0-9]{1,24}/[A-Z0-9]{1,24})");
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        final StompHeaderAccessor headers = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (headers == null || headers.getCommand() == null) return message;
        final StompCommand command = headers.getCommand();
        if (command == StompCommand.SEND) return null;
        if (command == StompCommand.SUBSCRIBE) {
            final String topic = headers.getDestination();
            if (topic == null || !destination.matcher(topic).matches()) return null;
        }
        return message;
    }
}
