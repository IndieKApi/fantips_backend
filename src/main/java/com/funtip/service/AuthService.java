package com.funtip.service;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import com.funtip.entity.Streamer;
import com.funtip.repository.StreamerRepository;

@Service
public class AuthService {

    @Value("${google.client.id}")
    private String clientId;

    @Value("${google.client.secret}")
    private String clientSecret;

    @Value("${google.redirect.uri}")
    private String redirectUri;
    
    @Value("${google.tokenUrl}")
    private String tokenUrl;
    
    @Value("${app.frontend.url}")
    private String frontendUrl;
    
    @Autowired
    private JwtService jwtService;
    
    @Autowired
    private StreamerRepository streamerRepository;
    
    @Autowired
    private RestTemplate restTemplate = new RestTemplate();



    public String handleGoogleLogin(String code) {

    	 MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
         params.add("code", code);
         params.add("client_id", clientId);
         params.add("client_secret", clientSecret);
         params.add("redirect_uri", redirectUri);
         params.add("grant_type", "authorization_code");
         
         HttpHeaders headersForCode = new HttpHeaders();
         headersForCode.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
         
         HttpEntity<MultiValueMap<String, String>> request = new HttpEntity<>(params, headersForCode);
         ResponseEntity<Map> tokenResponse = restTemplate.postForEntity(tokenUrl, request, Map.class);
         
         System.out.println(tokenResponse);
         
         String googleAccessToken = (String) tokenResponse.getBody().get("access_token");
         String googleRefreshToken = (String) tokenResponse.getBody().get("refresh_token");
         Integer expiresIn = (Integer) tokenResponse.getBody().get("expires_in");

         HttpHeaders headers = new HttpHeaders();
         headers.setBearerAuth(googleAccessToken);

         ResponseEntity<Map> userResponse = restTemplate.exchange(
                 "https://www.googleapis.com/oauth2/v2/userinfo",
                 HttpMethod.GET,
                 new HttpEntity<>(headers),
                 Map.class
         );

         Map<String, Object> userInfo = userResponse.getBody();
         
         String email   = (String) userInfo.get("email");
         String name    = (String) userInfo.get("name");
         String picture = (String) userInfo.get("picture");
         

         // STEP 3: Upsert streamer — create on first login, update on subsequent logins
         Optional<Streamer> existing = streamerRepository.findByEmail(email);

         Streamer streamer = existing.orElseGet(Streamer::new);
         streamer.setEmail(email);
         streamer.setName(name);
         streamer.setProfilePictureUrl(picture);
         streamer.setLastLogin(LocalDateTime.now());
         streamer.setGoogleAccessToken(googleAccessToken);
         streamer.setTokenExpiresAt(LocalDateTime.now().plusSeconds(expiresIn));
         
         if (googleRefreshToken != null) {
             streamer.setGoogleRefreshToken(googleRefreshToken);
         }
         
         if (streamer.getStreamKey() == null) {
             streamer.setStreamKey(generateStreamKey());
             streamer.setDonationPageActive(true); //first time login set donation page active at first time login
         }
         

         streamerRepository.save(streamer);

         // STEP 4: Issue your own JWT
         String jwt = jwtService.generateToken(email);

         // STEP 5: Return JWT + basic profile to frontend
         return frontendUrl + "/auth/callback"
         + "?jwtToken=" + jwt
         + "&email=" + email
         + "&name=" + name
         + "&pictureUrl=" + picture
         + "&fantipkey=" + streamer.getStreamKey();
    }
    
    private String generateStreamKey() {
        return "ft_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }
}