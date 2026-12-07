package ma.locavite.notification.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "webpush")
public class WebPushProperties {

    private boolean enabled = true;
    private Vapid vapid = new Vapid();

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public Vapid getVapid() {
        return vapid;
    }

    public void setVapid(Vapid vapid) {
        this.vapid = vapid;
    }

    public static class Vapid {
        private String publicKey = "";
        private String privateKey = "";
        private String subject = "mailto:contact@locavite.ma";

        public String getPublicKey() {
            return publicKey;
        }

        public void setPublicKey(String publicKey) {
            this.publicKey = publicKey;
        }

        public String getPrivateKey() {
            return privateKey;
        }

        public void setPrivateKey(String privateKey) {
            this.privateKey = privateKey;
        }

        public String getSubject() {
            return subject;
        }

        public void setSubject(String subject) {
            this.subject = subject;
        }

        public boolean isConfigured() {
            return publicKey != null && !publicKey.isBlank()
                    && privateKey != null && !privateKey.isBlank();
        }
    }
}
