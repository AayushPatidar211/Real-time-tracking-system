package com.transport;

import com.transport.config.AppProperties;
import com.transport.entity.Trip;
import com.transport.entity.User;
import com.transport.enums.TripStatus;
import com.transport.enums.UserRole;
import com.transport.repository.TripRepository;
import com.transport.security.UserPrincipal;
import com.transport.service.JwtService;
import com.transport.websocket.StompAuthChannelInterceptor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StompAuthChannelInterceptorTest {

    @Mock
    private TripRepository tripRepository;

    private JwtService jwtService;
    private StompAuthChannelInterceptor interceptor;

    @BeforeEach
    void setUp() throws Exception {
        AppProperties props = new AppProperties();
        props.getJwt().setSecret("test-jwt-secret-key-at-least-64-characters-long-for-unit-testing");
        jwtService = new JwtService(props, new MockEnvironment());
        var initMethod = JwtService.class.getDeclaredMethod("init");
        initMethod.setAccessible(true);
        initMethod.invoke(jwtService);

        interceptor = new StompAuthChannelInterceptor(jwtService, tripRepository);
    }

    @Test
    void shouldAllowGuestConnectWithoutHeaderRejectInvalidJwtAndAcceptValidJwt() {
        StompHeaderAccessor guestHeader = StompHeaderAccessor.create(StompCommand.CONNECT);
        guestHeader.setLeaveMutable(true);
        Message<byte[]> msgGuest = MessageBuilder.createMessage(new byte[0], guestHeader.getMessageHeaders());
        Message<?> guestOut = interceptor.preSend(msgGuest, null);
        assertThat(guestOut).isNotNull();
        assertThat(guestHeader.getUser()).isNotNull();

        StompHeaderAccessor invalidHeader = StompHeaderAccessor.create(StompCommand.CONNECT);
        invalidHeader.setNativeHeader("Authorization", "Bearer invalid.jwt.token");
        Message<byte[]> msgInvalid = MessageBuilder.createMessage(new byte[0], invalidHeader.getMessageHeaders());
        assertThatThrownBy(() -> interceptor.preSend(msgInvalid, null))
                .isInstanceOf(MessageDeliveryException.class);

        User driver = User.builder().id(UUID.randomUUID()).mobileNumber("+919876543210").role(UserRole.DRIVER).build();
        String token = jwtService.generateAccessToken(driver);

        StompHeaderAccessor validHeader = StompHeaderAccessor.create(StompCommand.CONNECT);
        validHeader.setNativeHeader("Authorization", "Bearer " + token);
        validHeader.setLeaveMutable(true);
        Message<byte[]> msgValid = MessageBuilder.createMessage(new byte[0], validHeader.getMessageHeaders());

        Message<?> out = interceptor.preSend(msgValid, null);
        assertThat(out).isNotNull();
        assertThat(validHeader.getUser()).isNotNull();
    }

    @Test
    void shouldRestrictGuestSubscriptionsToActiveTripsAndBlockPrivateQueuesOrSends() {
        UUID activeTripId = UUID.randomUUID();
        Trip activeTrip = Trip.builder()
                .id(activeTripId)
                .driver(User.builder().id(UUID.randomUUID()).build())
                .status(TripStatus.ACTIVE)
                .build();
        when(tripRepository.findByIdWithDetails(activeTripId)).thenReturn(Optional.of(activeTrip));

        StompHeaderAccessor guestConnect = StompHeaderAccessor.create(StompCommand.CONNECT);
        guestConnect.setLeaveMutable(true);
        interceptor.preSend(MessageBuilder.createMessage(new byte[0], guestConnect.getMessageHeaders()), null);
        var guestAuth = guestConnect.getUser();

        StompHeaderAccessor subPublicTopic = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        subPublicTopic.setDestination("/topic/trip/" + activeTripId + "/location");
        subPublicTopic.setUser(guestAuth);
        assertThat(interceptor.preSend(MessageBuilder.createMessage(new byte[0], subPublicTopic.getMessageHeaders()), null))
                .isNotNull();

        StompHeaderAccessor subPrivateQueue = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        subPrivateQueue.setDestination("/user/queue/pickup-requests");
        subPrivateQueue.setUser(guestAuth);
        assertThatThrownBy(() -> interceptor.preSend(MessageBuilder.createMessage(new byte[0], subPrivateQueue.getMessageHeaders()), null))
                .isInstanceOf(MessageDeliveryException.class);

        StompHeaderAccessor sendGps = StompHeaderAccessor.create(StompCommand.SEND);
        sendGps.setDestination("/app/trip/" + activeTripId + "/location");
        sendGps.setUser(guestAuth);
        assertThatThrownBy(() -> interceptor.preSend(MessageBuilder.createMessage(new byte[0], sendGps.getMessageHeaders()), null))
                .isInstanceOf(MessageDeliveryException.class);

        StompHeaderAccessor sendPickup = StompHeaderAccessor.create(StompCommand.SEND);
        sendPickup.setDestination("/app/pickup/request");
        sendPickup.setUser(guestAuth);
        assertThatThrownBy(() -> interceptor.preSend(MessageBuilder.createMessage(new byte[0], sendPickup.getMessageHeaders()), null))
                .isInstanceOf(MessageDeliveryException.class);
    }

    @Test
    void shouldPreventPassengerFromSendingGpsAndPreventDirectBrokerPublishing() {
        UUID tripId = UUID.randomUUID();
        UserPrincipal passenger = new UserPrincipal(UUID.randomUUID(), "+919876543211", UserRole.PASSENGER);
        var auth = new UsernamePasswordAuthenticationToken(passenger, null, passenger.getAuthorities());

        StompHeaderAccessor sendGps = StompHeaderAccessor.create(StompCommand.SEND);
        sendGps.setDestination("/app/trip/" + tripId + "/location");
        sendGps.setUser(auth);
        assertThatThrownBy(() -> interceptor.preSend(MessageBuilder.createMessage(new byte[0], sendGps.getMessageHeaders()), null))
                .isInstanceOf(MessageDeliveryException.class);

        StompHeaderAccessor directTopic = StompHeaderAccessor.create(StompCommand.SEND);
        directTopic.setDestination("/topic/trip/" + tripId + "/location");
        directTopic.setUser(auth);
        assertThatThrownBy(() -> interceptor.preSend(MessageBuilder.createMessage(new byte[0], directTopic.getMessageHeaders()), null))
                .isInstanceOf(MessageDeliveryException.class);
    }

    @Test
    void shouldRejectUnauthorizedSubscribeToCompletedTrip() {
        UUID tripId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UserPrincipal passenger = new UserPrincipal(UUID.randomUUID(), "+919876543211", UserRole.PASSENGER);
        var auth = new UsernamePasswordAuthenticationToken(passenger, null, passenger.getAuthorities());

        Trip completedTrip = Trip.builder()
                .id(tripId)
                .driver(User.builder().id(ownerId).build())
                .status(TripStatus.COMPLETED)
                .build();
        when(tripRepository.findByIdWithDetails(tripId)).thenReturn(Optional.of(completedTrip));

        StompHeaderAccessor sub = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        sub.setDestination("/topic/trip/" + tripId + "/location");
        sub.setUser(auth);
        assertThatThrownBy(() -> interceptor.preSend(MessageBuilder.createMessage(new byte[0], sub.getMessageHeaders()), null))
                .isInstanceOf(MessageDeliveryException.class);
    }
}
