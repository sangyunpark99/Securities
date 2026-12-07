package com.sangyunpark99.securitiesserver.order.exchange;

import com.sangyunpark99.common.TradeEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.List;

@Component
@RequiredArgsConstructor
public class ExchangeClient {

    private static final ParameterizedTypeReference<List<TradeEvent>> TRADE_EVENTS = new ParameterizedTypeReference<>() {
    };

    private final RestClient exchangeRestClient;

    public List<TradeEvent> placeOrder(ExchangeOrderRequest request) {
        try {
            List<TradeEvent> trades = exchangeRestClient.post()
                    .uri("/orders")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(TRADE_EVENTS);
            return trades == null ? List.of() : trades;
        } catch (HttpClientErrorException e) {
            throw new ExchangeRejectedException(e);
        } catch (RestClientException e) {
            throw new ExchangeCallFailedException(e);
        }
    }
}
