package com.sports.transport;
import com.sports.platform.*;
import com.sports.domain.RuleException;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import static com.sports.domain.RuleException.require;
import static com.sports.platform.Accounts.str;
@Component
public class GameSocket extends TextWebSocketHandler {
    private final Json json;private final Accounts accounts;private final PlatformService platform;private final JdbcTemplate db;private final TransactionTemplate tx;private final MeterRegistry metrics;
    private final Map<String,Client> clients=new ConcurrentHashMap<>();
    private final AtomicLong commands=new AtomicLong(),failures=new AtomicLong();
    private record ExportData(byte[] bytes,String id,String user,long until) {}
    private static class Client {WebSocketSession socket;volatile String token,user;volatile ExportData download;Client(WebSocketSession socket){this.socket=new ConcurrentWebSocketSessionDecorator(socket,10000,2*1024*1024);} }
    public GameSocket(Json json,Accounts accounts,PlatformService platform,JdbcTemplate db,TransactionTemplate tx,MeterRegistry metrics){this.json=json;this.accounts=accounts;this.platform=platform;this.db=db;this.tx=tx;this.metrics=metrics;metrics.gauge("sports.ws.connections",clients,Map::size);}
    @Override public void afterConnectionEstablished(WebSocketSession session){session.setTextMessageSizeLimit(850000);clients.put(session.getId(),new Client(session));}
    @Override protected void handleTextMessage(WebSocketSession session,TextMessage message){
        Client c=clients.get(session.getId());String requestId="";
        try{
            require(message.getPayloadLength()<=850000,"MESSAGE_TOO_LARGE","消息超过大小限制");Map<String,Object> req=json.map(message.getPayload());requestId=str(req,"requestId");String type=str(req,"type");Map<String,Object> p=PlatformService.map(req.get("params"));Object result;
            String ip=session.getRemoteAddress()==null?"local":session.getRemoteAddress().getAddress().getHostAddress();commands.incrementAndGet();
            switch(type){
                case "PING" -> {if(c.token!=null)accounts.authenticate(c.token);result=Map.of("time",System.currentTimeMillis());}
                case "ACTIVITY" -> {accounts.touch(c.token);result=Map.of("active",true);}
                case "REGISTRATION_POLICY" -> result=accounts.registrationPolicy();
                case "GAME_DEBUG_EXPORT_START" -> {
                    String user=accounts.authenticate(c.token),gid=str(p,"gameId");accounts.requireAdmin(user);accounts.limit("debug-export:"+user,6);
                    byte[] bytes=platform.debugExport(user,gid);require(bytes.length<=64*1024*1024,"EXPORT_TOO_LARGE","记录包超过64MB，请联系管理员从数据库导出");
                    var export=new ExportData(bytes,UUID.randomUUID().toString(),user,System.currentTimeMillis()+600000);c.download=export;
                    result=Map.of("exportId",export.id(),"filename","sports-meet-debug-"+gid+".json.gz","bytes",bytes.length,"chunks",(bytes.length+24575)/24576,"sha256",java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes)));
                }
                case "GAME_DEBUG_EXPORT_CHUNK" -> {
                    String user=accounts.authenticate(c.token);accounts.requireAdmin(user);var export=c.download;require(export!=null&&Objects.equals(export.user(),user)&&System.currentTimeMillis()<export.until()&&Objects.equals(str(p,"exportId"),export.id()),"EXPORT_EXPIRED","下载已失效，请重新下载");
                    require(p.get("index") instanceof Number,"VALIDATION","无效分块序号");double value=((Number)p.get("index")).doubleValue();require(value>=0&&value==Math.rint(value)&&value<(export.bytes().length+24575)/24576,"VALIDATION","无效分块序号");int index=(int)value,start=index*24576;
                    result=Map.of("index",index,"data",Base64.getEncoder().encodeToString(Arrays.copyOfRange(export.bytes(),start,Math.min(start+24576,export.bytes().length))));
                }
                case "GAME_DEBUG_EXPORT_CLOSE" -> {String user=accounts.authenticate(c.token);accounts.requireAdmin(user);var export=c.download;if(export!=null&&Objects.equals(user,export.user())&&Objects.equals(str(p,"exportId"),export.id()))c.download=null;result=Map.of("closed",true);}
                case "REGISTER" -> result=Map.of("userId",accounts.register(p,ip));
                case "LOGIN" -> {Map<String,Object> login=accounts.login(p,ip);String candidate=str(login,"token");bind(c,candidate,accounts.authenticate(candidate));result=login;}
                case "AUTH" -> {String candidate=str(p,"token"),user=accounts.authenticate(candidate);bind(c,candidate,user);result=platform.read(c.user,"SYNC",Map.of());}
                case "REFRESH" -> {var refreshed=accounts.refresh(str(p,"refreshToken"));String candidate=str(refreshed,"token"),user=accounts.authenticate(candidate);bind(c,candidate,user);result=refreshed;}
                case "LOGOUT" -> {accounts.logout(c.token);bind(c,null,null);result=Map.of("loggedOut",true);}
                default -> {c.user=accounts.authenticate(c.token);Long version=req.get("expectedVersion")==null?null:PlatformService.number(req.get("expectedVersion"));result=platform.handle(c.user,str(req,"commandId"),type,p,version);}
            }
            metrics.counter("sports.commands","outcome","accepted").increment();send(c,Map.of("type","RESPONSE","requestId",requestId,"ok",true,"data",result));
        }catch(RuleException e){metrics.counter("sports.commands","outcome",e.code).increment();failures.incrementAndGet();send(c,Map.of("type","RESPONSE","requestId",requestId,"ok",false,"error",Map.of("code",e.code,"message",e.getMessage())));}
        catch(Exception e){failures.incrementAndGet();String trace=UUID.randomUUID().toString();org.slf4j.LoggerFactory.getLogger(getClass()).error("WS command failed trace={}",trace,e);send(c,Map.of("type","RESPONSE","requestId",requestId,"ok",false,"error",Map.of("code","TEMPORARILY_UNAVAILABLE","message","请求未完成，请使用原命令重试","traceId",trace)));}
    }
    @Override public void afterConnectionClosed(WebSocketSession session,CloseStatus status){clients.remove(session.getId());}
    @Override public void handleTransportError(WebSocketSession session,Throwable exception){clients.remove(session.getId());try{session.close();}catch(Exception ignored){}}
    private void bind(Client c,String token,String user){synchronized(c){if(!Objects.equals(user,c.user))c.download=null;c.token=token;c.user=user;}}
    private void expire(Client c,String checked,String message){synchronized(c){if(!Objects.equals(c.token,checked))return;c.token=null;c.user=null;c.download=null;send(c,Map.of("type","SESSION_EXPIRED","message",message));}}
    private boolean send(Client c,Object data){if(c==null)return false;try{if(!c.socket.isOpen())return false;c.socket.sendMessage(new TextMessage(json.write(data)));return true;}catch(Exception e){clients.remove(c.socket.getId());try{c.socket.close(CloseStatus.SESSION_NOT_RELIABLE);}catch(Exception ignored){}return false;}}
    @Scheduled(fixedDelay=250) public void deliver(){
        String lease=UUID.randomUUID().toString();
        List<Map<String,Object>> rows=tx.execute(t->{
            List<Map<String,Object>> selected=db.queryForList("SELECT id,room_id FROM outbox WHERE status='READY' OR (status='PROCESSING' AND lease_until<CURRENT_TIMESTAMP(6)) ORDER BY id LIMIT 100 FOR UPDATE SKIP LOCKED");
            for(var row:selected)db.update("UPDATE outbox SET status='PROCESSING',lease_owner=?,lease_until=DATE_ADD(CURRENT_TIMESTAMP(6),INTERVAL 30 SECOND),attempts=attempts+1 WHERE id=?",lease,row.get("id"));return selected;
        });
        if(rows==null||rows.isEmpty())return;
        Set<String> rooms=new HashSet<>();boolean all=false,success=true;for(var row:rows){if(row.get("room_id")==null)all=true;else rooms.add(str(row,"room_id"));}
        for(Client c:clients.values())if(c.user!=null){String checked=c.token;try{
            String user=accounts.authenticate(checked);String rid=str(accounts.user(user),"current_room");
            if(all||rooms.contains(rid)){Object data=platform.read(user,"SYNC",Map.of());synchronized(c){if(Objects.equals(c.token,checked)&&!send(c,Map.of("type","SYNC","reset",true,"data",data)))success=false;}}
        }catch(RuleException e){if(e.code.equals("UNAUTHENTICATED")){expire(c,checked,e.getMessage());}else{success=false;metrics.counter("sports.outbox.retries").increment();}}
         catch(Exception failure){success=false;metrics.counter("sports.outbox.retries").increment();}}
        for(var row:rows){if(success)db.update("UPDATE outbox SET status='SENT',delivered_at=CURRENT_TIMESTAMP(6),lease_owner=NULL,lease_until=NULL WHERE id=? AND lease_owner=?",row.get("id"),lease);
            else db.update("UPDATE outbox SET status='READY',lease_owner=NULL,lease_until=NULL WHERE id=? AND lease_owner=?",row.get("id"),lease);}
    }
    @Scheduled(fixedDelay=1000) public void expireRooms(){for(Client c:clients.values()){var export=c.download;if(export!=null&&System.currentTimeMillis()>=export.until()&&c.download==export)c.download=null;}platform.expireRooms();}
    @Scheduled(fixedDelay=1000) public void advance(){platform.background();}
}
