package de.agiehl;

import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static java.net.http.HttpResponse.BodyHandlers.ofString;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class TableHttpTest {
    @LocalServerPort
    private int port;
    private final ObjectMapper json = new ObjectMapper();
    private final HttpClient admin = client();
    private final HttpClient player = client();
    private final HttpClient observer = client();

    @Test
    void independentSessionsShareRollsAndOnlyTheRightRoleCanAct() throws Exception {
        String code = json.readTree(post(admin, "/api/spiele", "{}").body()).get("code").asString();
        assertTrue(code.matches("[0-9]{4}"));
        String path = "/api/spiele/" + code;
        assertTrue(get(admin, "/spiel/" + code).contains("Würfelbegleiter"));
        assertTrue(get(player, path).contains("\"join\":true"));
        assertEquals(200, post(player, path + "/beitritt", "{\"name\":\"Jägerin\"}").statusCode());
        assertEquals(200, post(observer, path + "/beitritt", "{\"name\":\"Gast\"}").statusCode());
        var state = json.readTree(get(admin, path));
        assertTrue(state.get("admin").asBoolean());
        assertTrue(state.get("me").isNull());
        assertEquals(2, state.get("players").size());
        String id = state.at("/players/0/id").asString();
        assertEquals(6, state.at("/players/0/health").asInt());
        int v = state.get("version").asInt();
        var health = Map.of("action","HEALTH","version",v,"playerId",id,"amount",-1);
        assertEquals(403, action(observer,path,health).statusCode());
        assertEquals(200, action(admin,path,health).statusCode());
        assertEquals(409, action(admin,path,health).statusCode());
        var start = Map.of("action","START","version",v+1,"playerId",id,"red",1);
        assertEquals(200, action(admin,path,start).statusCode());
        var white = Map.of("action","WHITE","version",v+2,"amount",1);
        assertEquals(403, action(observer,path,white).statusCode());
        assertEquals(403, action(admin,path,white).statusCode());
        assertEquals(200, action(player,path,white).statusCode());
        var listener = observer.sendAsync(request(path + "?after=" + (v+3)).GET().build(), ofString());
        var rolled = action(player,path,Map.of("action","ROLL","version",v+3));
        assertEquals(200, rolled.statusCode(), rolled.body());
        var observed = json.readTree(listener.get(5, TimeUnit.SECONDS).body());
        assertEquals(json.readTree(rolled.body()).get("trial"), observed.get("trial"));
        assertEquals(2, observed.at("/history/0/roll").size());
        int latest = observed.get("version").asInt();
        var finish = Map.of("action","FINISH","version",latest);
        assertEquals(403, action(player,path,finish).statusCode());
        assertEquals(200, action(admin,path,finish).statusCode());
        assertTrue(json.readTree(get(observer,path)).get("trial").isNull());
        assertTrue(get(admin, "/webjars/bootstrap/5.3.8/css/bootstrap.min.css").contains("Bootstrap"));
    }

    private static HttpClient client() {
        return HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).timeout(Duration.ofSeconds(10));
    }

    private HttpResponse<String> action(HttpClient client, String path, Map<String, ?> command) throws Exception {
        return post(client, path + "/aktionen", json.writeValueAsString(command));
    }

    private HttpResponse<String> post(HttpClient client, String path, String body) throws Exception {
        return client.send(request(path).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), ofString());
    }

    private String get(HttpClient client, String path) throws Exception {
        return client.send(request(path).GET().build(), ofString()).body();
    }
}
