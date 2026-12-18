package dev.nero.incidentlane;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties="spring.datasource.url=jdbc:h2:mem:incident_test;DB_CLOSE_DELAY=-1")
class IncidentTest {
    @Autowired TestRestTemplate http;

    String create() {
        var response = http.postForEntity("/incidents", Map.of("title", "Demo search unavailable"), Map.class);
        assertThat(response.getStatusCode().value()).isEqualTo(201);
        return "/incidents/" + response.getBody().get("id");
    }

    int move(String path, int revision) {
        return http.postForEntity(path, Map.of("revision",revision,"note","Checked demo logs"), Map.class).getStatusCode().value();
    }

    @Test void lifecycle() {
        String path = create();
        assertThat(move(path+"/resolve",0)).isEqualTo(409);
        assertThat(move(path+"/acknowledge",0)).isEqualTo(200);
        assertThat(move(path+"/resolve",1)).isEqualTo(200);
        assertThat(http.getForObject(path, Map.class)).containsEntry("phase","RESOLVED");
        assertThat(http.getForObject(path+"/events", Object[].class)).hasSize(3);
    }

    @Test void concurrentAcknowledgementsWriteExactlyOneEvent() {
        String path = create();
        var calls = IntStream.range(0,8).mapToObj(i -> CompletableFuture.supplyAsync(() -> move(path+"/acknowledge",0))).toList();
        assertThat(calls.stream().map(CompletableFuture::join).toList()).containsExactlyInAnyOrder(200,409,409,409,409,409,409,409);
        assertThat(http.getForObject(path+"/events", Object[].class)).hasSize(2);
    }

    @Test void badInputAndUnknownId() {
        assertThat(http.postForEntity("/incidents", Map.of("title"," "), Map.class).getStatusCode().value()).isEqualTo(400);
        assertThat(move("/incidents/"+UUID.randomUUID()+"/acknowledge",0)).isEqualTo(404);
        String path = create();
        assertThat(http.postForEntity(path+"/acknowledge",Map.of("note","missing revision"),Map.class).getStatusCode().value()).isEqualTo(400);
        assertThat(http.getForObject(path+"/events", Object[].class)).hasSize(1);
    }
}
