package com.example.orderservice.service;

import com.example.orderservice.dto.OrderRequestDTO;
import com.example.orderservice.dto.OrderResponseDTO;
import com.example.orderservice.dto.ProductResponseDTO;
import com.example.orderservice.entity.Order;
import com.example.orderservice.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class OrderServiceImpl implements OrderService {

    private final OrderRepository orderRepository;
    private final WebClient.Builder webClientBuilder;
    private final RedisTemplate<String, Object> redisTemplate;

    @Override
    public OrderResponseDTO placeOrder(OrderRequestDTO request) {
        ProductResponseDTO product;

        // Redis
        String key = "product:" + request.getProductId();
        product = (ProductResponseDTO) redisTemplate.opsForValue().get(key);

        if (product == null) {
            product = webClientBuilder.build()
                    .get()
                    .uri("http://localhost:8081/products/" + request.getProductId())
                    .retrieve()
                    .bodyToMono(ProductResponseDTO.class)
                    .block();

            redisTemplate.opsForValue().set(key, product);
        }

        String status;
        if (product.getStockQuantity() >= request.getQuantity()) {
            status = "CONFIRMED";

            webClientBuilder.build()
                    .put()
                    .uri("http://localhost:8081/products/" + request.getProductId() + "/decrease-stock?quantity=" + request.getQuantity())
                    .retrieve()
                    .bodyToMono(Void.class)
                    .block();
        } else {
            status = "FAILED";
        }

        Order order = Order.builder()
                .productId(request.getProductId())
                .quantity(request.getQuantity())
                .status(status)
                .build();
        orderRepository.save(order);

        return new OrderResponseDTO(order.getId(), order.getProductId(), order.getQuantity(), order.getStatus());
    }

    @Override
    public List<OrderResponseDTO> getAllOrders() {
        return orderRepository.findAll()
                .stream()
                .map(o -> new OrderResponseDTO(o.getId(), o.getProductId(), o.getQuantity(), o.getStatus()))
                .collect(Collectors.toList());
    }
}

