package com.sports.platform;

import com.sports.domain.RuleException;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;

@Service
public class JwtTokens {
    private static final String ISSUER="sports-meet-server";
    private final SecretKey key;
    private final long lifetime;
    private final String keyVersion;
    String keyVersion(){return keyVersion;}
    private final JwtParser parser;
    public record Identity(String user,String session,long version) {}
    public JwtTokens(@Value("${app.jwt.secret}") String secret,@Value("${app.jwt.expire-seconds:7200}") long seconds){
        if(secret==null||secret.isBlank()||secret.getBytes(StandardCharsets.UTF_8).length<32)
            throw new IllegalStateException("SPORTS_JWT_SECRET must contain at least 32 UTF-8 bytes; supply a random secret through the environment");
        if(seconds<60||seconds>604800)throw new IllegalStateException("SPORTS_JWT_EXPIRE_SECONDS must be between 60 and 604800");
        keyVersion=Json.sha(secret);key=Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));lifetime=seconds;
        parser=Jwts.parser().verifyWith(key).requireIssuer(ISSUER).build();
    }
    public Map<String,Object> issue(String user,String session,long version){
        Instant now=Instant.now(),expiry=now.plusSeconds(lifetime);
        String token=Jwts.builder().issuer(ISSUER).subject(user).id(session).claim("ver",version)
            .issuedAt(Date.from(now)).expiration(Date.from(expiry)).signWith(key,Jwts.SIG.HS256).compact();
        return Map.of("token",token,"expiresAt",expiry.toEpochMilli(),"expiresIn",lifetime);
    }
    public Identity parse(String token){return parse(token,false);}
    // Only logout can inspect an expired, but correctly signed, token to revoke its session.
    public Identity forLogout(String token){return parse(token,true);}
    private Identity parse(String token,boolean allowExpired){
        try{
            if(token==null||token.length()>4096)throw new IllegalArgumentException();
            Claims claims;
            try{var signed=parser.parseSignedClaims(token);if(!"HS256".equals(signed.getHeader().getAlgorithm()))throw new IllegalArgumentException();claims=signed.getPayload();}
            catch(ExpiredJwtException e){if(!allowExpired||!"HS256".equals(e.getHeader().getAlgorithm())||!ISSUER.equals(e.getClaims().getIssuer()))throw e;claims=e.getClaims();}
            String user=claims.getSubject(),session=claims.getId();Number version=claims.get("ver",Number.class);
            if(user==null||session==null||!session.matches("[a-f0-9-]{36}")||version==null||version.longValue()<0||claims.getExpiration()==null||claims.getIssuedAt()==null||!ISSUER.equals(claims.getIssuer()))throw new IllegalArgumentException();
            return new Identity(user,session,version.longValue());
        }catch(JwtException|IllegalArgumentException e){throw new RuleException("UNAUTHENTICATED","登录令牌无效或已过期，请重新登录");}
    }
}
