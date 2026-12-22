package com.vanipy.sapi;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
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

  private ServerSocket server;
  private Thread acceptor;
  private final List<String> requests = new CopyOnWriteArrayList<>();
  private final List<String> authorizations = new CopyOnWriteArrayList<>();
  private volatile int status = 200;
  private volatile String body = "{\"balance\":42}";

  /**
   * A tiny HTTP server on the address the app calls. Written by hand rather than mocked: the app's
   * own request line, header and response handling are what this test is about.
   */
  @Before
  public void startBackend() throws Exception {
    server = new ServerSocket(PORT, 4, java.net.InetAddress.getByName("127.0.0.1"));
    acceptor =
        new Thread(
            () -> {
              while (!server.isClosed()) {
                try (Socket socket = server.accept()) {
                  BufferedReader in =
                      new BufferedReader(
                          new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                  String requestLine = in.readLine();
                  String header;
                  String authorization = null;
                  while ((header = in.readLine()) != null && !header.isEmpty()) {
                    if (header.toLowerCase().startsWith("authorization:")) {
                      authorization = header.substring("authorization:".length()).trim();
                    }
                  }
                  if (requestLine != null) {
                    String[] parts = requestLine.split(" ");
                    requests.add(parts.length > 1 ? parts[1] : "");
                    authorizations.add(authorization == null ? "" : authorization);
                  }
                  byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                  OutputStream out = socket.getOutputStream();
                  out.write(
                      ("HTTP/1.1 "
                              + status
                              + (status == 200 ? " OK" : " Error")
                              + "\r\nContent-Length: "
                              + bytes.length
                              + "\r\n\r\n")
                          .getBytes(StandardCharsets.UTF_8));
                  out.write(bytes);
                  out.flush();
                } catch (Exception closed) {
                  return;
                }
              }
            });
    acceptor.setDaemon(true);
    acceptor.start();
  }

  @After
  public void stopBackend() throws Exception {
    server.close();
  }

  private MainActivity activity() {
    return Robolectric.buildActivity(MainActivity.class).setup().get();
  }

  private static void idle(long millis) {
    Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(millis));
  }

  /**
   * Waits for the app to show something other than the request it just started. The call runs on the
   * app's own thread and answers on the main looper, so the test has to let real time pass and drain
   * the looper until the answer lands; idling alone would only run what is already queued.
   */
  private static String awaitAnswer(MainActivity a) throws Exception {
    long deadline = System.currentTimeMillis() + 15000;
    while (System.currentTimeMillis() < deadline) {
      idle(50);
      String shown = output(a).getText().toString();
      if (!shown.equals("Requesting\u2026")) return shown;
      Thread.sleep(50);
    }
    return output(a).getText().toString();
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
  public void aGoodTokenAsksTheBackendAndShowsWhatCameBack() throws Exception {
    MainActivity a = activity();
    ((EditText) findEditText(a)).setText(TOKEN);

    button(a, "Check backend").performClick();
    awaitAnswer(a);

    assertEquals("the health path is the one asked for", List.of("/health"), requests);
    assertEquals("with the token as a bearer", "Bearer " + TOKEN, authorizations.get(0));
    assertTrue("and the answer is shown: " + output(a).getText(),
        output(a).getText().toString().startsWith("HTTP 200"));
    assertTrue(output(a).getText().toString().contains("{\"balance\":42}"));
  }

  @Test
  public void theBalanceButtonAsksItsOwnPath() throws Exception {
    MainActivity a = activity();
    ((EditText) findEditText(a)).setText(TOKEN);

    button(a, "Test BCA balance").performClick();
    awaitAnswer(a);

    assertEquals(List.of("/balance"), requests);
  }

  @Test
  public void anErrorStatusShowsTheErrorBodyNotTheEmptyStream() throws Exception {
    status = 401;
    body = "{\"error\":\"bad token\"}";
    MainActivity a = activity();
    ((EditText) findEditText(a)).setText(TOKEN);

    button(a, "Check backend").performClick();
    String shown = awaitAnswer(a);

    assertTrue("the status is shown: " + shown, shown.startsWith("HTTP 401"));
    assertTrue("with the body the backend sent for it: " + shown, shown.contains("bad token"));
  }

  @Test
  public void aBackendThatIsNotThereIsReportedWithoutCrashing() throws Exception {
    server.close();
    MainActivity a = activity();
    ((EditText) findEditText(a)).setText(TOKEN);

    button(a, "Check backend").performClick();
    String shown = awaitAnswer(a);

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

  @Test
  public void leavingTheScreenStopsItsWorkerThread() {
    org.robolectric.android.controller.ActivityController<MainActivity> controller =
        Robolectric.buildActivity(MainActivity.class).setup();
    MainActivity a = controller.get();

    controller.destroy();

    assertTrue("the pool is shut down with the screen", a.pool.isShutdown());
  }

  @Test
  public void aConnectionThatCannotBeOpenedAtAllIsReported() throws Exception {
    MainActivity a = activity();
    ((EditText) findEditText(a)).setText(TOKEN);
    MainActivity.Opener shipped = MainActivity.openConnectionFor;
    MainActivity.openConnectionFor = url -> { throw new IllegalStateException("no network stack"); };
    try {
      button(a, "Check backend").performClick();
      String shown = awaitAnswer(a);

      assertTrue("the failure is named: " + shown, shown.startsWith("Request failed: "));
      assertEquals("and the screen says nothing was answered", false, shown.contains("HTTP"));
    } finally {
      MainActivity.openConnectionFor = shipped;
    }
  }
}
