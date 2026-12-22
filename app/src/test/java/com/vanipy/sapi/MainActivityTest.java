package com.vanipy.sapi;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import com.sun.net.httpserver.HttpServer;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The tester screen: the token it insists on, the call it makes, and what it shows for each answer.
 *
 * <p>The backend is a real local HTTP server on the address the app calls, so the request, the
 * status, the body and the connection failure are the app's own code path rather than a mock.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 32)
public class MainActivityTest {

  private static final String TOKEN = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
  private static final int PORT = 8787;

  private HttpServer server;
  private final List<String> requests = new CopyOnWriteArrayList<>();
  private final List<String> authorizations = new CopyOnWriteArrayList<>();
  private volatile int status = 200;
  private volatile String body = "{\"balance\":42}";

  @Before
  public void startBackend() throws Exception {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", PORT), 0);
    server.createContext(
        "/",
        exchange -> {
          requests.add(exchange.getRequestURI().getPath());
          authorizations.add(exchange.getRequestHeaders().getFirst("Authorization"));
          byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
          exchange.sendResponseHeaders(status, bytes.length);
          try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
          }
        });
    server.setExecutor(null);
    server.start();
  }

  @After
  public void stopBackend() {
    server.stop(0);
  }

  private MainActivity activity() {
    return Robolectric.buildActivity(MainActivity.class).setup().get();
  }

  private static void idle(long millis) {
    Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(millis));
  }

  private static Button button(MainActivity a, String label) {
    android.view.ViewGroup root = (android.view.ViewGroup) a.findViewById(android.R.id.content);
    return find(root, label);
  }

  private static Button find(android.view.ViewGroup group, String label) {
    for (int i = 0; i < group.getChildCount(); i++) {
      android.view.View child = group.getChildAt(i);
      if (child instanceof Button && label.contentEquals(((Button) child).getText())) {
        return (Button) child;
      }
      if (child instanceof android.view.ViewGroup) {
        Button hit = find((android.view.ViewGroup) child, label);
        if (hit != null) return hit;
      }
    }
    return null;
  }

  private static TextView output(MainActivity a) {
    android.view.ViewGroup root = (android.view.ViewGroup) a.findViewById(android.R.id.content);
    return lastTextView(root);
  }

  private static TextView lastTextView(android.view.ViewGroup group) {
    TextView last = null;
    for (int i = 0; i < group.getChildCount(); i++) {
      android.view.View child = group.getChildAt(i);
      if (child instanceof TextView) last = (TextView) child;
      if (child instanceof android.view.ViewGroup) {
        TextView inner = lastTextView((android.view.ViewGroup) child);
        if (inner != null) last = inner;
      }
    }
    return last;
  }

  @Test
  public void theScreenOffersBothChecksAndSaysWhereTheCredentialsLive() {
    MainActivity a = activity();

    assertTrue(button(a, "Check backend") != null);
    assertTrue(button(a, "Test BCA balance") != null);
    assertTrue(
        "the screen says the credentials never leave the computer: " + output(a).getText(),
        output(a).getText().toString().contains("BCA credentials stay on the computer"));
  }

  @Test
  public void aTokenThatIsNotSixtyFourHexCharactersIsRefusedBeforeAnyCall() {
    MainActivity a = activity();

    button(a, "Check backend").performClick();
    idle(200);

    assertEquals("Enter the local tester token.", output(a).getText().toString());
    assertTrue("nothing was sent", requests.isEmpty());
  }

  @Test
  public void aGoodTokenAsksTheBackendAndShowsWhatCameBack() {
    MainActivity a = activity();
    ((EditText) findEditText(a)).setText(TOKEN);

    button(a, "Check backend").performClick();
    idle(1500);

    assertEquals("the health path is the one asked for", List.of("/health"), requests);
    assertEquals("with the token as a bearer", "Bearer " + TOKEN, authorizations.get(0));
    assertTrue("and the answer is shown: " + output(a).getText(),
        output(a).getText().toString().startsWith("HTTP 200"));
    assertTrue(output(a).getText().toString().contains("{\"balance\":42}"));
  }

  @Test
  public void theBalanceButtonAsksItsOwnPath() {
    MainActivity a = activity();
    ((EditText) findEditText(a)).setText(TOKEN);

    button(a, "Test BCA balance").performClick();
    idle(1500);

    assertEquals(List.of("/balance"), requests);
  }

  @Test
  public void anErrorStatusShowsTheErrorBodyNotTheEmptyStream() {
    status = 401;
    body = "{\"error\":\"bad token\"}";
    MainActivity a = activity();
    ((EditText) findEditText(a)).setText(TOKEN);

    button(a, "Check backend").performClick();
    idle(1500);

    String shown = output(a).getText().toString();
    assertTrue("the status is shown: " + shown, shown.startsWith("HTTP 401"));
    assertTrue("with the body the backend sent for it: " + shown, shown.contains("bad token"));
  }

  @Test
  public void aBackendThatIsNotThereIsReportedWithoutCrashing() throws Exception {
    server.stop(0);
    MainActivity a = activity();
    ((EditText) findEditText(a)).setText(TOKEN);

    button(a, "Check backend").performClick();
    idle(6000);

    String shown = output(a).getText().toString();
    assertTrue("the failure is named: " + shown, shown.startsWith("Request failed: "));
  }

  private static EditText findEditText(MainActivity a) {
    return firstEditText((android.view.ViewGroup) a.findViewById(android.R.id.content));
  }

  private static EditText firstEditText(android.view.ViewGroup group) {
    for (int i = 0; i < group.getChildCount(); i++) {
      android.view.View child = group.getChildAt(i);
      if (child instanceof EditText) return (EditText) child;
      if (child instanceof android.view.ViewGroup) {
        EditText hit = firstEditText((android.view.ViewGroup) child);
        if (hit != null) return hit;
      }
    }
    return null;
  }
}
