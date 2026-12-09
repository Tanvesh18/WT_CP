package com.tripshield.backend.security;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Pattern;
import java.time.Instant;
import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.util.Locale;
import com.tripshield.backend.repository.TripRepository;
import com.tripshield.backend.service.TravelerNotifications;
import org.springframework.transaction.annotation.Transactional;
@RestController @RequestMapping("/api/auth")
public class AuthController {
 private final UserRepository users; private final Access access;
 private final TripRepository trips; private final TravelerNotifications notifications;
 private final BCryptPasswordEncoder encoder=new BCryptPasswordEncoder();
 @Value("${tripshield.coordinator.email:}") private String coordinatorEmail = "";
 @Value("${tripshield.coordinator.password:}") private String coordinatorPassword = "";
 public AuthController(UserRepository users,Access access,TripRepository trips,TravelerNotifications notifications){this.users=users;this.access=access;this.trips=trips;this.notifications=notifications;}
 public record Credentials(@NotBlank @Email @Pattern(regexp="^[^@\\s]+@(?=[A-Za-z0-9-]*[A-Za-z])[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}$", message="Enter a valid email address with a letter-based domain ending") String email,@NotBlank String password) {}
 public record Registration(@NotBlank @Size(max=100) String name,@NotBlank @Email @Size(max=254) @Pattern(regexp="^[^@\\s]+@(?=[A-Za-z0-9-]*[A-Za-z])[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}$", message="Enter a valid email address with a letter-based domain ending") String email,@NotBlank String password) {}
 public record Session(String token,String name,String email,String role,Instant expiresAt) {}
 @PostMapping("/register") public Session register(@Valid @RequestBody Registration input){
  if(input.name().trim().isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Name is required");
  int passwordBytes=input.password().getBytes(StandardCharsets.UTF_8).length;
  if(passwordBytes<8 || passwordBytes>72) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Password must be 8 to 72 bytes");
  String email=input.email().trim().toLowerCase(Locale.ROOT);
  if(email.equalsIgnoreCase(coordinatorEmail) || users.findByEmailIgnoreCase(email).isPresent()) throw new ResponseStatusException(HttpStatus.CONFLICT,"Email already registered");
  AppUser user=new AppUser(); user.name=input.name().trim(); user.email=email; user.passwordHash=encoder.encode(input.password()); user.role="TRAVELER";
  users.save(user); return session(user);
 }
 @PostMapping("/login") @Transactional public Session login(@Valid @RequestBody Credentials input){
  String email=input.email().trim().toLowerCase(Locale.ROOT);
  AppUser user=users.findByEmailIgnoreCase(email).orElse(null);
  if(user==null && !coordinatorEmail.isBlank() && !coordinatorPassword.isBlank() && email.equalsIgnoreCase(coordinatorEmail) && input.password().equals(coordinatorPassword)) {
   user=new AppUser(); user.name="Coordinator"; user.email=email; user.passwordHash=encoder.encode(coordinatorPassword); user.role="COORDINATOR"; user=users.save(user);
   Long coordinatorId = user.id;
   trips.findAll().stream().filter(trip -> "REQUESTED".equals(trip.lifecycle)).forEach(trip -> notifications.bookingRequestedFor(trip, coordinatorId));
  }
  if(user==null || !encoder.matches(input.password(),user.passwordHash)) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Invalid email or password");
  return session(user);
 }
 @GetMapping("/me") public Session me(){AppUser u=access.current();return new Session("",u.name,u.email,u.role,access.currentExpiresAt());}
 @PostMapping("/logout") public void logout(){access.logout(); var web=web(); if(web!=null){cookie(web.getRequest(),web.getResponse(),Access.SESSION_COOKIE,"",true,true);cookie(web.getRequest(),web.getResponse(),Access.CSRF_COOKIE,"",false,true);}}
 private Session session(AppUser user){
  access.invalidateExisting();
  String token=access.issue(user);
  var web=web();
  if(web!=null && "1".equals(web.getRequest().getHeader("X-TripShield-Browser"))){
   cookie(web.getRequest(),web.getResponse(),Access.SESSION_COOKIE,token,true,false);
   cookie(web.getRequest(),web.getResponse(),Access.CSRF_COOKIE,access.csrfToken(token),false,false);
   return new Session("",user.name,user.email,user.role,access.expiresAt(token));
  }
  return new Session(token,user.name,user.email,user.role,access.expiresAt(token));
 }
 private ServletRequestAttributes web(){var attributes=RequestContextHolder.getRequestAttributes();return attributes instanceof ServletRequestAttributes servlet?servlet:null;}
 private void cookie(HttpServletRequest request,HttpServletResponse response,String name,String value,boolean httpOnly,boolean clear){
  ResponseCookie valueCookie=ResponseCookie.from(name,value).httpOnly(httpOnly).secure(request.isSecure()).sameSite("Lax")
    .path(httpOnly?"/api":"/").maxAge(clear?Duration.ZERO:Duration.ofHours(12)).build();
  response.addHeader(HttpHeaders.SET_COOKIE,valueCookie.toString());
 }
}
