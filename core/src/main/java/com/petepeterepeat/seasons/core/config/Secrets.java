// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.config;

import java.net.URI;
import java.util.Optional;
import org.spongepowered.configurate.objectmapping.meta.Comment;

/**
 * {@code plugins/Seasons/secrets.yml}, overridden by the environment variables {@code
 * SEASONS_DISCORD_WEBHOOK} and {@code SEASONS_ADMIN_WEBHOOK}. Never logged or echoed: {@link
 * #toString} redacts.
 *
 * @param discordWebhook the public Discord channel's webhook
 * @param adminWebhook the admins' webhook for alerts
 * @param seed the world's seed as the admin set it (M13), which wins over the one detected from the
 *     world and is never overwritten by it; a secret like the rest (see {@link
 *     com.petepeterepeat.seasons.core.picker.SeedSecret})
 */
public record Secrets(
    @Comment("Discord webhook for reminders and announcements.") Optional<URI> discordWebhook,
    @Comment("Discord webhook for admin alerts (tripwire hits, recovery runs, reconcile repairs).")
        Optional<URI> adminWebhook,
    @Comment(
            "The world's seed, only if it isn't the one the world's files carry, such as on a test copy (M13). Empty: Seasons reads it from the world. Either way it is a secret: never on the dashboard, in the log, the audit log or on Discord, and Seasons never writes it here.")
        Optional<Long> seed) {
  public Secrets(Optional<URI> discordWebhook, Optional<URI> adminWebhook) {
    this(discordWebhook, adminWebhook, Optional.empty());
  }

  public static Secrets none() {
    return new Secrets(Optional.empty(), Optional.empty(), Optional.empty());
  }

  @Override
  public String toString() {
    return "Secrets[discordWebhook="
        + (discordWebhook.isPresent() ? "<set>" : "<none>")
        + ", adminWebhook="
        + (adminWebhook.isPresent() ? "<set>" : "<none>")
        + ", seed="
        + (seed.isPresent() ? "<set>" : "<none>")
        + "]";
  }
}
