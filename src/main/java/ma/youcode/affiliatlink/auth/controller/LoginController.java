package ma.youcode.affiliatlink.auth.controller;

import jakarta.validation.Valid;
import ma.youcode.affiliatlink.auth.dto.IssuedRefreshToken;
import ma.youcode.affiliatlink.auth.dto.LoginRequest;
import ma.youcode.affiliatlink.auth.dto.LoginResponse;
import ma.youcode.affiliatlink.auth.dto.RefreshRequest;
import ma.youcode.affiliatlink.auth.entity.AuthAccount;
import ma.youcode.affiliatlink.auth.exception.InvalidLoginException;
import ma.youcode.affiliatlink.auth.exception.InvalidRefreshTokenException;
import ma.youcode.affiliatlink.auth.service.AccessTokenService;
import ma.youcode.affiliatlink.auth.service.LoginService;
import ma.youcode.affiliatlink.auth.service.RefreshTokenService;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class LoginController {

    private final LoginService loginService;
    private final AccessTokenService accessTokenService;
    private final RefreshTokenService refreshTokenService;

    public LoginController(LoginService loginService,
                           AccessTokenService accessTokenService,
                           RefreshTokenService refreshTokenService) {
        this.loginService = loginService;
        this.accessTokenService = accessTokenService;
        this.refreshTokenService = refreshTokenService;
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        AuthAccount account = loginService.authenticate(request);
        IssuedRefreshToken issued = refreshTokenService.createRefreshToken(account.getId());
        String accessToken = accessTokenService.createAccessToken(account, issued.sessionId());

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new LoginResponse(accessToken, issued.token()));
    }

    @PostMapping("/refresh")
    public ResponseEntity<LoginResponse> refresh(@Valid @RequestBody RefreshRequest request) {
        LoginResponse response = refreshTokenService.refresh(request.refreshToken());

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(response);
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@Valid @RequestBody RefreshRequest request) {
        refreshTokenService.logout(request.refreshToken());
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(InvalidLoginException.class)
    public ResponseEntity<ProblemDetail> handleInvalidLogin(InvalidLoginException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.UNAUTHORIZED, exception.getMessage());
        problem.setProperty("code", "INVALID_CREDENTIALS");

        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(problem);
    }

    @ExceptionHandler(InvalidRefreshTokenException.class)
    public ResponseEntity<ProblemDetail> handleInvalidRefreshToken(
            InvalidRefreshTokenException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.UNAUTHORIZED, exception.getMessage());
        problem.setProperty("code", "INVALID_REFRESH_TOKEN");

        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(problem);
    }
}