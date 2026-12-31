package app.xenet.client;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.io.InterruptedIOException;
import okhttp3.*;

public class CountryProbeTest {
    @Test public void extractsOnlyCountryCodes() {
        assertEquals("NL", CountryProbe.country("nl\n"));
        assertEquals("IR", CountryProbe.country("fl=123\r\nloc=IR\r\ncolo=FRA\r\n"));
        assertEquals("DE", CountryProbe.country("{\"country\":\"de\",\"city\":\"Frankfurt\"}"));
        for (String invalid : new String[]{"", "loc=XX", "loc=ZZ", "loc=123", "colo=IR", "error", "{bad", "<html>Blocked</html>"}) {
            assertEquals("", CountryProbe.country(invalid));
        }
    }

    @Test public void timeoutAndBlockedProviderStillUseIndependentFallback() throws Exception {
        AtomicInteger requests = new AtomicInteger();
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            if (requests.incrementAndGet() == 1) {
                chain.call().cancel(); // OkHttp also marks calls canceled when their timeout fires.
                throw new InterruptedIOException("timeout");
            }
            if (requests.get() == 2) {
                return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(403).message("Forbidden").body(ResponseBody.create("IR", MediaType.get("text/plain"))).build();
            }
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK")
                .body(ResponseBody.create("{\"country\":\"DE\"}", MediaType.get("application/json")))
                .build();
        }).build();
        CountryProbe probe = new CountryProbe(Runnable::run);
        BlockingQueue<String> answers = new LinkedBlockingQueue<>();
        try {
            probe.start(client, answers::add);
            assertEquals("DE", answers.poll(3, TimeUnit.SECONDS));
            assertEquals(3, requests.get());
        } finally {
            probe.cancel();
            client.dispatcher().executorService().shutdownNow();
        }
    }

    @Test public void canceledLookupCannotUpdateTheNextConnection() throws Exception {
        BlockingQueue<Runnable> main = new LinkedBlockingQueue<>();
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain ->
            new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body(ResponseBody.create("loc=IR",MediaType.get("text/plain"))).build()
        ).build();
        CountryProbe probe = new CountryProbe(main::add);
        AtomicInteger calls = new AtomicInteger();
        try {
            probe.start(client,code -> calls.incrementAndGet());
            Runnable pending = main.poll(3,TimeUnit.SECONDS);
            assertNotNull(pending);
            probe.cancel();
            pending.run();
            assertEquals(0,calls.get());
        } finally {
            probe.cancel();
            client.dispatcher().executorService().shutdownNow();
        }
    }
}
