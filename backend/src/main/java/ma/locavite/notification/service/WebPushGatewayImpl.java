package ma.locavite.notification.service;

import ma.locavite.notification.config.WebPushProperties;
import ma.locavite.notification.domain.PushSubscription;
import nl.martijndwars.webpush.Notification;
import nl.martijndwars.webpush.PushService;
import org.apache.http.HttpResponse;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.Security;

@Component
public class WebPushGatewayImpl implements WebPushGateway {

    private static final Logger log = LoggerFactory.getLogger(WebPushGatewayImpl.class);

    private final WebPushProperties properties;
    private volatile PushService pushService;

    public WebPushGatewayImpl(WebPushProperties properties) {
        this.properties = properties;
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(new BouncyCastleProvider());
        }
    }

    @Override
    public int send(PushSubscription subscription, String jsonPayload) {
        if (!properties.isEnabled()) {
            log.debug("WebPush désactivé : envoi ignoré pour endpoint={}", subscription.getEndpoint());
            return 200;
        }
        if (!properties.getVapid().isConfigured()) {
            log.warn("Clés VAPID non configurées : envoi push ignoré pour userId={}", subscription.getUserId());
            return 200;
        }
        try {
            PushService client = getOrInitPushService();
            Notification notification = new Notification(
                    subscription.getEndpoint(),
                    subscription.getP256dh(),
                    subscription.getAuth(),
                    jsonPayload.getBytes(StandardCharsets.UTF_8)
            );
            HttpResponse response = client.send(notification);
            int statusCode = response != null && response.getStatusLine() != null
                    ? response.getStatusLine().getStatusCode()
                    : 500;
            log.debug("WebPush envoyé [userId={}, status={}]", subscription.getUserId(), statusCode);
            return statusCode;
        } catch (Exception e) {
            log.error("Erreur lors de l'envoi WebPush [userId={}, endpoint={}]: {}",
                    subscription.getUserId(), subscription.getEndpoint(), e.getMessage());
            return 500;
        }
    }

    private PushService getOrInitPushService() throws Exception {
        if (pushService == null) {
            synchronized (this) {
                if (pushService == null) {
                    PushService created = new PushService();
                    created.setPublicKey(properties.getVapid().getPublicKey());
                    created.setPrivateKey(properties.getVapid().getPrivateKey());
                    created.setSubject(properties.getVapid().getSubject());
                    pushService = created;
                }
            }
        }
        return pushService;
    }
}
