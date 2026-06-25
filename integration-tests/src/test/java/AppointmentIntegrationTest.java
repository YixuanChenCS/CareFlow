import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.notNullValue;

import io.restassured.RestAssured;
import io.restassured.path.json.JsonPath;
import io.restassured.response.Response;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

public class AppointmentIntegrationTest {

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    @BeforeAll
    static void setUp() {
        RestAssured.baseURI = "http://localhost:4004";
    }

    @BeforeEach
    void requireGateway() {
        Assumptions.assumeTrue(isServiceAvailable("localhost", 4004),
                "api-gateway is not running on localhost:4004");
    }

    private static boolean isServiceAvailable(String host, int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), (int) Duration.ofSeconds(1).toMillis());
            return true;
        } catch (IOException ignored) {
            return false;
        }
    }

    @Test
    void shouldCreateListUpdateAndCancelAppointment() {
        String token = getToken();
        UUID patientId = UUID.fromString("123e4567-e89b-12d3-a456-426614174000");
        LocalDateTime startTime = LocalDateTime.now().plusDays(5).withSecond(0).withNano(0);
        LocalDateTime endTime = startTime.plusMinutes(30);

        Response createResponse = given()
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .body("""
                        {
                          "patientId": "%s",
                          "startTime": "%s",
                          "endTime": "%s",
                          "reason": "Integration test appointment",
                          "notes": "Initial notes",
                          "version": 0
                        }
                        """.formatted(patientId, startTime.format(FORMATTER), endTime.format(FORMATTER)))
                .when()
                .post("/api/appointments")
                .then()
                .statusCode(201)
                .body("id", notNullValue())
                .body("status", equalTo("SCHEDULED"))
                .extract()
                .response();

        JsonPath created = createResponse.jsonPath();
        String appointmentId = created.getString("id");
        int version = created.getInt("version");

        given()
                .header("Authorization", "Bearer " + token)
                .when()
                .get("/api/appointments?patientId=%s&status=SCHEDULED&page=1&size=20&sort=startTime,asc"
                        .formatted(patientId))
                .then()
                .statusCode(200)
                .body("appointments.id", hasItem(appointmentId));

        LocalDateTime updatedStart = startTime.plusHours(2);
        LocalDateTime updatedEnd = updatedStart.plusMinutes(45);
        Response updateResponse = given()
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .body("""
                        {
                          "patientId": "%s",
                          "startTime": "%s",
                          "endTime": "%s",
                          "reason": "Integration test appointment updated",
                          "notes": "Updated notes",
                          "version": %d
                        }
                        """.formatted(patientId, updatedStart.format(FORMATTER),
                        updatedEnd.format(FORMATTER), version))
                .when()
                .put("/api/appointments/{id}", appointmentId)
                .then()
                .statusCode(200)
                .body("reason", equalTo("Integration test appointment updated"))
                .extract()
                .response();

        int updatedVersion = updateResponse.jsonPath().getInt("version");

        given()
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .body("""
                        {
                          "notes": "Cancelled from integration test",
                          "version": %d
                        }
                        """.formatted(updatedVersion))
                .when()
                .post("/api/appointments/{id}/cancel", appointmentId)
                .then()
                .statusCode(200)
                .body("status", equalTo("CANCELLED"))
                .body("cancelledAt", notNullValue());
    }

    private static String getToken() {
        return given()
                .contentType("application/json")
                .body("""
                        {
                          "email": "testuser@test.com",
                          "password": "password123"
                        }
                        """)
                .when()
                .post("/auth/login")
                .then()
                .statusCode(200)
                .extract()
                .jsonPath()
                .getString("token");
    }
}
