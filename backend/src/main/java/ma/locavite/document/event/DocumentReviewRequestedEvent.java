package ma.locavite.document.event;

import ma.locavite.document.domain.Document;

public record DocumentReviewRequestedEvent(Document document) {
}
