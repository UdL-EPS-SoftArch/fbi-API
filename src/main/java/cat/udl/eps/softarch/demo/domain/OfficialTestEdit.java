package cat.udl.eps.softarch.demo.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;

/** Save response metadata for an edit that created a version of an official test. */
public record OfficialTestEdit(long version, long attemptCount, @JsonIgnore boolean correctionAvailable) {
}
