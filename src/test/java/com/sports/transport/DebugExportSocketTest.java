package com.sports.transport;
import com.sports.platform.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.socket.*;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
class DebugExportSocketTest {
 @Test void chunksReassembleAndCannotBeReadAfterReleaseOrFromAnotherConnection() throws Exception {
  var json=new Json(new ObjectMapper());var accounts=mock(Accounts.class);var platform=mock(PlatformService.class);var socket=mock(WebSocketSession.class);var second=mock(WebSocketSession.class);when(socket.getId()).thenReturn("one");when(second.getId()).thenReturn("two");when(socket.isOpen()).thenReturn(true);when(second.isOpen()).thenReturn(true);when(accounts.authenticate("token")).thenReturn("user");when(platform.read(anyString(),eq("SYNC"),anyMap())).thenReturn(Map.of());
  byte[] original=new byte[70000];new Random(42).nextBytes(original);when(platform.debugExport("user","game")).thenReturn(original);
  List<Map<String,Object>> responses=new ArrayList<>();for(var client:List.of(socket,second))doAnswer(call->{responses.add(json.map(((TextMessage)call.getArgument(0)).getPayload()));return null;}).when(client).sendMessage(any());
  var service=new GameSocket(json,accounts,platform,mock(JdbcTemplate.class),mock(TransactionTemplate.class),new SimpleMeterRegistry());service.afterConnectionEstablished(socket);service.afterConnectionEstablished(second);
  for(var client:List.of(socket,second))service.handleTextMessage(client,new TextMessage(json.write(Map.of("requestId","auth","type","AUTH","params",Map.of("token","token")))));
  service.handleTextMessage(socket,new TextMessage(json.write(Map.of("requestId","start","type","GAME_DEBUG_EXPORT_START","params",Map.of("gameId","game")))));var meta=(Map<?,?>)responses.getLast().get("data");assertEquals(3,meta.get("chunks"));String id=(String)meta.get("exportId");
  var assembled=new java.io.ByteArrayOutputStream();for(int i=0;i<3;i++){service.handleTextMessage(socket,new TextMessage(json.write(Map.of("requestId","chunk","type","GAME_DEBUG_EXPORT_CHUNK","params",Map.of("exportId",id,"index",i)))));assembled.write(Base64.getDecoder().decode((String)((Map<?,?>)responses.getLast().get("data")).get("data")));}assertArrayEquals(original,assembled.toByteArray());assertEquals(java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(original)),meta.get("sha256"));
  doThrow(new com.sports.domain.RuleException("FORBIDDEN","需要超级管理员权限")).when(accounts).requireAdmin("user");
  for(String type:List.of("GAME_DEBUG_EXPORT_START","GAME_DEBUG_EXPORT_CHUNK","GAME_DEBUG_EXPORT_CLOSE")){
   service.handleTextMessage(socket,new TextMessage(json.write(Map.of("requestId","denied","type",type,"params",Map.of("gameId","game","exportId",id,"index",0)))));
   assertEquals("FORBIDDEN",((Map<?,?>)responses.getLast().get("error")).get("code"));
  }
  doNothing().when(accounts).requireAdmin("user");
  service.handleTextMessage(second,new TextMessage(json.write(Map.of("requestId","other","type","GAME_DEBUG_EXPORT_CHUNK","params",Map.of("exportId",id,"index",0)))));assertEquals(false,responses.getLast().get("ok"));
  service.handleTextMessage(socket,new TextMessage(json.write(Map.of("requestId","bad","type","GAME_DEBUG_EXPORT_CHUNK","params",Map.of("exportId",id,"index",3)))));assertEquals(false,responses.getLast().get("ok"));
  service.handleTextMessage(socket,new TextMessage(json.write(Map.of("requestId","close","type","GAME_DEBUG_EXPORT_CLOSE","params",Map.of("exportId",id)))));
  service.handleTextMessage(socket,new TextMessage(json.write(Map.of("requestId","expired","type","GAME_DEBUG_EXPORT_CHUNK","params",Map.of("exportId",id,"index",0)))));assertEquals(false,responses.getLast().get("ok"));
 }
}
