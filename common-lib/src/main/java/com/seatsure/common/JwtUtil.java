package com.seatsure.common;
import io.jsonwebtoken.*;import io.jsonwebtoken.security.Keys;import java.nio.charset.StandardCharsets;import java.time.*;import java.util.Date;import java.util.UUID;import javax.crypto.SecretKey;
public final class JwtUtil {
 private final SecretKey accessKey,refreshKey; private final String issuer;
 public JwtUtil(String accessSecret,String refreshSecret,String issuer){if(accessSecret.equals(refreshSecret))throw new IllegalArgumentException("JWT secrets must differ");accessKey=key(accessSecret);refreshKey=key(refreshSecret);this.issuer=issuer;}
 private static SecretKey key(String s){if(s==null||s.length()<32)throw new IllegalArgumentException("JWT secret must be at least 32 characters");return Keys.hmacShaKeyFor(s.getBytes(StandardCharsets.UTF_8));}
 public String access(String subject,String role){return token(subject,role,Duration.ofMinutes(15),accessKey,"access");}
 public String refresh(String subject,String role){return token(subject,role,Duration.ofDays(7),refreshKey,"refresh");}
 private String token(String sub,String role,Duration ttl,SecretKey key,String type){Instant now=Instant.now();return Jwts.builder().id(UUID.randomUUID().toString()).subject(sub).issuer(issuer).claim("role",role).claim("type",type).issuedAt(Date.from(now)).expiration(Date.from(now.plus(ttl))).signWith(key).compact();}
 public Claims parseAccess(String token){return parse(token,accessKey,"access");} public Claims parseRefresh(String token){return parse(token,refreshKey,"refresh");}
 private Claims parse(String token,SecretKey key,String type){Claims c=Jwts.parser().verifyWith(key).requireIssuer(issuer).build().parseSignedClaims(token).getPayload();if(!type.equals(c.get("type",String.class)))throw new JwtException("wrong token type");return c;}
}
