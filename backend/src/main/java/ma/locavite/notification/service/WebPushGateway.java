package ma.locavite.notification.service;

import ma.locavite.notification.domain.PushSubscription;

public interface WebPushGateway {

    /**
     * Envoie une notification push WebPush (RFC 8291 / VAPID) à l'abonnement cible.
     *
     * @return code HTTP retourné par le service push (ex. 201, 404, 410), ou 200 en mode désactivé.
     */
    int send(PushSubscription subscription, String jsonPayload);
}
