package com.transport.websocket;

import com.transport.entity.Trip;
import com.transport.enums.TripStatus;
import com.transport.enums.UserRole;
import com.transport.exception.UnauthorizedException;
import com.transport.repository.TripRepository;
import com.transport.security.UserPrincipal;
import com.transport.service.JwtService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;

import java.security.Principal;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
@RequiredArgsConstructor
@Slf4j
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private static final Pattern TOPIC_TRIP_PATTERN =
            Pattern.compile("^/topic/trip/([0-9a-fA-F\\-]{36})/(location|status|route|tracking-status)$");
    private static final Pattern APP_TRIP_PATTERN =
            Pattern.compile("^/app/trip/([0-9a-fA-F\\-]{36})/(location|sync)$");

    private final JwtService jwtService;
    private final TripRepository tripRepository;

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }

        StompCommand command = accessor.getCommand();
        if (StompCommand.CONNECT.equals(command)) {
            authenticateConnect(accessor);
        } else if (StompCommand.SUBSCRIBE.equals(command)) {
            authorizeSubscribe(accessor);
        } else if (StompCommand.SEND.equals(command)) {
            authorizeSend(accessor);
        }

        return message;
    }

    private void authenticateConnect(StompHeaderAccessor accessor) {
        String authHeader = accessor.getFirstNativeHeader("Authorization");
        if (authHeader == null) {
            authHeader = accessor.getFirstNativeHeader("authorization");
        }
        if (authHeader == null || authHeader.isBlank()) {
            accessor.setUser(new UsernamePasswordAuthenticationToken(
                    new GuestPrincipal(), null, List.of(new SimpleGrantedAuthority("ROLE_GUEST"))));
            return;
        }
        if (!authHeader.startsWith("Bearer ")) {
            throw new MessageDeliveryException("Invalid Bearer JWT token in STOMP CONNECT headers");
        }
        String token = authHeader.substring(7).trim();
        try {
            UserPrincipal principal = jwtService.parseAccessToken(token);
            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
            accessor.setUser(authentication);
        } catch (UnauthorizedException ex) {
            throw new MessageDeliveryException("Invalid or expired JWT token");
        }
    }

    private void authorizeSubscribe(StompHeaderAccessor accessor) {
        Object principalObj = extractPrincipalObject(accessor);
        boolean isGuest = principalObj instanceof GuestPrincipal;
        UserPrincipal user = principalObj instanceof UserPrincipal up ? up : null;
        if (!isGuest && user == null) {
            throw new MessageDeliveryException("Unauthenticated STOMP session");
        }

        String dest = accessor.getDestination();
        if (dest == null) {
            throw new MessageDeliveryException("Subscription destination is required");
        }

        if ("/user/queue/search-updates".equals(dest)
                || "/user/queue/pickup-requests".equals(dest)
                || "/user/queue/errors".equals(dest)) {
            if (isGuest) {
                throw new MessageDeliveryException("Guest sessions cannot subscribe to private user queues");
            }
            return;
        }

        Matcher tripMatcher = TOPIC_TRIP_PATTERN.matcher(dest);
        if (tripMatcher.matches()) {
            UUID tripId = UUID.fromString(tripMatcher.group(1));
            Trip trip = tripRepository.findByIdWithDetails(tripId)
                    .orElseThrow(() -> new MessageDeliveryException("Trip not found"));
            boolean isDriverOwner = user != null && trip.getDriver().getId().equals(user.getId());
            if (!isDriverOwner && trip.getStatus() != TripStatus.ACTIVE) {
                throw new MessageDeliveryException("Cannot subscribe to a non-active trip");
            }
            return;
        }

        throw new MessageDeliveryException("Unauthorized STOMP subscription destination: " + dest);
    }

    private void authorizeSend(StompHeaderAccessor accessor) {
        Object principalObj = extractPrincipalObject(accessor);
        if (!(principalObj instanceof UserPrincipal user)) {
            throw new MessageDeliveryException("Guest sessions cannot send STOMP messages");
        }
        String dest = accessor.getDestination();
        if (dest == null || !dest.startsWith("/app/")) {
            throw new MessageDeliveryException("Direct client publishing to broker destinations is forbidden");
        }

        Matcher tripMatcher = APP_TRIP_PATTERN.matcher(dest);
        if (tripMatcher.matches()) {
            if (user.getRole() != UserRole.DRIVER) {
                throw new MessageDeliveryException("Only drivers can send trip telemetry or sync requests");
            }
            UUID tripId = UUID.fromString(tripMatcher.group(1));
            if (tripRepository.findByIdAndDriverId(tripId, user.getId()).isEmpty()) {
                throw new MessageDeliveryException("Driver does not own trip " + tripId);
            }
            return;
        }

        if ("/app/pickup/request".equals(dest)) {
            if (user.getRole() != UserRole.PASSENGER) {
                throw new MessageDeliveryException("Only passengers can send pickup requests");
            }
            return;
        }

        if ("/app/pickup/respond".equals(dest)) {
            if (user.getRole() != UserRole.DRIVER) {
                throw new MessageDeliveryException("Only drivers can respond to pickup requests");
            }
            return;
        }

        throw new MessageDeliveryException("Unknown or unauthorized STOMP application destination: " + dest);
    }

    private Object extractPrincipalObject(StompHeaderAccessor accessor) {
        Principal principal = accessor.getUser();
        if (principal instanceof UsernamePasswordAuthenticationToken auth) {
            return auth.getPrincipal();
        }
        throw new MessageDeliveryException("Unauthenticated STOMP session");
    }

    public static final class GuestPrincipal implements Principal {
        @Override
        public String getName() {
            return "guest";
        }
    }
}
