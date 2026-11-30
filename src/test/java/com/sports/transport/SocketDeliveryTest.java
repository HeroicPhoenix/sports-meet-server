package com.sports.transport;
import com.sports.platform.*;
import com.sports.domain.RuleException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.web.socket.*;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
class SocketDeliveryTest {
 @Test void roomChangeDuringOutboxDeliveryDoesNotRevokeSession() throws Exception {
  var accounts=mock(Accounts.class);var platform=mock(PlatformService.class);var db=mock(JdbcTemplate.class);var tx=mock(TransactionTemplate.class);var socket=mock(WebSocketSession.class);
  when(socket.getId()).thenReturn("socket");when(socket.isOpen()).thenReturn(true);when(accounts.authenticate("token")).thenReturn("user");when(accounts.user("user")).thenReturn(Map.of("current_room","room"));
  when(platform.read(eq("user"),eq("SYNC"),anyMap())).thenReturn(Map.of("user",Map.of("id","user"))).thenThrow(new RuleException("NOT_ROOM_MEMBER","你已不在此房间")).thenReturn(Map.of("user",Map.of("id","user")));
  when(tx.execute(any())).thenAnswer(call->{TransactionCallback<Object> callback=call.getArgument(0);return callback.doInTransaction(new SimpleTransactionStatus());});
  when(db.queryForList(anyString())).thenReturn(List.of(Map.of("id",1,"room_id","room")));
  var service=new GameSocket(new Json(new ObjectMapper()),accounts,platform,db,tx,new SimpleMeterRegistry());service.afterConnectionEstablished(socket);
  service.handleTextMessage(socket,new TextMessage("{\"requestId\":\"auth\",\"type\":\"AUTH\",\"params\":{\"token\":\"token\"}}"));
  service.deliver();service.deliver();
  var messages=org.mockito.ArgumentCaptor.forClass(WebSocketMessage.class);verify(socket,atLeast(2)).sendMessage(messages.capture());
  assertTrue(messages.getAllValues().stream().noneMatch(m->m.getPayload().toString().contains("SESSION_EXPIRED")));assertTrue(messages.getAllValues().stream().anyMatch(m->m.getPayload().toString().contains("\"type\":\"SYNC\"")));
  verify(accounts,atLeast(3)).authenticate("token");
 }
}
