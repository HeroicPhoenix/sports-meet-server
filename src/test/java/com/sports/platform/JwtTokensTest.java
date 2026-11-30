package com.sports.platform;
import com.sports.domain.RuleException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class JwtTokensTest {
 static final String SECRET="integration-test-only-jwt-secret-32-bytes-minimum";
 @Test void validatesSignedIdentityAndRejectsTamperingWrongKeyAndOpaqueTokens(){
  var jwt=new JwtTokens(SECRET,7200);String sid=UUID.randomUUID().toString();String token=(String)jwt.issue("user",sid,3).get("token");
  assertEquals(new JwtTokens.Identity("user",sid,3),jwt.parse(token));
  String[] parts=token.split("\\.");parts[1]=Base64.getUrlEncoder().withoutPadding().encodeToString("{\"sub\":\"admin\"}".getBytes(StandardCharsets.UTF_8));
  assertThrows(RuleException.class,()->jwt.parse(String.join(".",parts)));
  assertThrows(RuleException.class,()->new JwtTokens("another-independent-signing-key-32-bytes-minimum",7200).parse(token));
  assertThrows(RuleException.class,()->jwt.parse("previous-random-session-token"));
  assertThrows(RuleException.class,()->jwt.parse(null));
 }
 @Test void expiredTokenIsOnlyAcceptedForRevocationAndRequiredClaimsAreEnforced(){
  var jwt=new JwtTokens(SECRET,7200);var key=Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));String sid=UUID.randomUUID().toString();
  String expired=Jwts.builder().issuer("sports-meet-server").subject("user").id(sid).claim("ver",1).issuedAt(Date.from(Instant.now().minusSeconds(120))).expiration(Date.from(Instant.now().minusSeconds(60))).signWith(key,Jwts.SIG.HS256).compact();
  assertThrows(RuleException.class,()->jwt.parse(expired));assertEquals(sid,jwt.forLogout(expired).session());
  String missing=Jwts.builder().issuer("sports-meet-server").subject("user").id(sid).claim("ver",1).signWith(key,Jwts.SIG.HS256).compact();assertThrows(RuleException.class,()->jwt.parse(missing));
  String wrongIssuer=Jwts.builder().issuer("other-app").subject("user").id(sid).claim("ver",1).issuedAt(new Date()).expiration(Date.from(Instant.now().plusSeconds(60))).signWith(key,Jwts.SIG.HS256).compact();assertThrows(RuleException.class,()->jwt.parse(wrongIssuer));
 }
 @Test void rejectsInvalidDeploymentSettings(){assertThrows(IllegalStateException.class,()->new JwtTokens("",7200));assertThrows(IllegalStateException.class,()->new JwtTokens("short",7200));assertThrows(IllegalStateException.class,()->new JwtTokens(SECRET,0));}
}
