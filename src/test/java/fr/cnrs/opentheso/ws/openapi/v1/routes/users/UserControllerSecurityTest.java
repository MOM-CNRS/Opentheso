package fr.cnrs.opentheso.ws.openapi.v1.routes.users;

import fr.cnrs.opentheso.entites.User;
import fr.cnrs.opentheso.repositories.UserRepository;
import fr.cnrs.opentheso.services.ApiKeyService;
import fr.cnrs.opentheso.services.UserRoleGroupService;
import fr.cnrs.opentheso.services.UserService;
import fr.cnrs.opentheso.utils.MD5Password;
import fr.cnrs.opentheso.ws.openapi.helper.ApiKeyState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Le contributeur 7 (clé « cle-contrib ») ne peut agir que sur son compte ; le super-admin 1 (« cle-admin ») sur tous. */
class UserControllerSecurityTest {

    private UserRepository userRepository;
    private ApiKeyService apiKeyService;
    private UserRoleGroupService userRoleGroupService;
    private UserService userService;
    private PasswordEncoder passwordEncoder;
    private UserController controller;
    private User victim;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        apiKeyService = mock(ApiKeyService.class);
        userRoleGroupService = mock(UserRoleGroupService.class);
        userService = mock(UserService.class);
        passwordEncoder = mock(PasswordEncoder.class);
        controller = new UserController(userRepository, apiKeyService, userRoleGroupService, userService,
                passwordEncoder, new LoginAttemptLimiter());
        stubKey("cle-contrib", User.builder().id(7).username("contrib").isSuperAdmin(false).build());
        stubKey("cle-admin", User.builder().id(1).username("admin").isSuperAdmin(true).build());
        when(apiKeyService.checkApiKey("cle-fausse")).thenReturn(ApiKeyState.INVALID);
        victim = User.builder().id(2).username("cible").mail("cible@x.fr").password("$2a$hash").isSuperAdmin(true).build();
        when(userRepository.findById(2)).thenReturn(Optional.of(victim));
        when(userRepository.findById(7)).thenReturn(Optional.of(User.builder().id(7).username("contrib").build()));
        when(passwordEncoder.encode(anyString())).thenAnswer(inv -> "bcrypt(" + inv.getArgument(0) + ")");
        when(apiKeyService.generateApiKey(anyString(), anyInt())).thenReturn("ot_nouvelle");
        when(apiKeyService.saveApiKey(anyString(), anyInt())).thenReturn(true);
    }

    @Test
    void aContributorCannotModifyAnotherAccount() {
        var response = controller.updateUser("cle-contrib", 2, dto("pirate", "pirate@x.fr", "nouveau"));

        assertEquals(403, response.getStatusCode().value());
        verify(userRepository, never()).save(any());
        assertEquals("cible", victim.getUsername());
    }

    @Test
    void aContributorCannotRegenerateAnotherAccountKey() {
        var response = controller.generateApiKey("cle-contrib", 2);

        assertEquals(403, response.getStatusCode().value());
        verify(apiKeyService, never()).saveApiKey(anyString(), anyInt());
    }

    @Test
    void aContributorUpdatesOnlyHisOwnProfileAndNotHisRole() {
        var own = dto("contrib2", "c@x.fr", "secret");
        own.setIdRole(1);
        own.setIdProject("1");
        own.setActive(false);

        var response = controller.updateUser("cle-contrib", 7, own);

        assertEquals(200, response.getStatusCode().value());
        verify(userRoleGroupService, never()).updateUserRoleOnGroup(anyInt(), anyInt(), anyInt());
    }

    @Test
    void passwordsAreStoredHashed() {
        controller.updateUser("cle-admin", 2, dto("cible", "cible@x.fr", "clair"));

        assertEquals("bcrypt(clair)", victim.getPassword());
    }

    @Test
    void anEmptyPasswordKeepsTheCurrentOne() {
        controller.updateUser("cle-admin", 2, dto("cible", "cible@x.fr", ""));

        assertEquals("$2a$hash", victim.getPassword());
    }

    @Test
    void aNewKeyResponseNeverContainsThePasswordHash() {
        var response = controller.generateApiKey("cle-admin", 2);

        assertEquals(200, response.getStatusCode().value());
        @SuppressWarnings("unchecked")
        Map<String, Object> body = (Map<String, Object>) response.getBody();
        assertFalse(body.containsKey("password"));
        assertEquals("ot_nouvelle", body.get("apiKey"));
    }

    @Test
    void missingOrInvalidKeyAnswers401InsteadOf500() {
        assertEquals(401, controller.updateUser(null, 2, dto("a", "a@x.fr", "b")).getStatusCode().value());
        assertEquals(401, controller.generateApiKey("cle-fausse", 2).getStatusCode().value());
        assertEquals(401, controller.deleteUser(null, 2).getStatusCode().value());
        assertEquals(401, controller.searchUser(null, null).getStatusCode().value());
        assertEquals(401, controller.createUser(null, dto("a", "a@x.fr", "b")).getStatusCode().value());
    }

    @Test
    void onlyASuperAdminCreatesOrDeletesAccounts() {
        assertEquals(403, controller.createUser("cle-contrib", dto("a", "a@x.fr", "b")).getStatusCode().value());
        assertEquals(403, controller.deleteUser("cle-contrib", 2).getStatusCode().value());
        verify(userRepository, never()).delete(any(User.class));
    }

    @Test
    void loginIsBlockedAfterRepeatedFailures() {
        var credentials = new fr.cnrs.opentheso.ws.openapi.v1.routes.users.AuthentificationDto();
        credentials.setLogin("admin");
        credentials.setPassword("faux");
        for (int i = 0; i < LoginAttemptLimiter.MAX_FAILURES; i++) {
            assertEquals(404, controller.createUser(credentials).getStatusCode().value());
        }

        assertEquals(429, controller.createUser(credentials).getStatusCode().value());
        assertTrue(LoginAttemptLimiter.MAX_FAILURES > 0);
    }

    private void stubKey(String key, User user) {
        when(apiKeyService.checkApiKey(key)).thenReturn(ApiKeyState.VALID);
        when(userService.getUserByApiKey(MD5Password.getEncodedPassword(key))).thenReturn(user);
    }

    private static UserDto dto(String login, String mail, String password) {
        var dto = new UserDto();
        dto.setLogin(login);
        dto.setMail(mail);
        dto.setPassword(password);
        return dto;
    }
}
