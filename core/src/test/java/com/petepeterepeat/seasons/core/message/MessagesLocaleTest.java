// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.message;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Each player's language (M15): lang/ files, the fallback chain, a changed line winning. */
class MessagesLocaleTest {
  @TempDir Path dir;

  @Test
  void aPlayerSeesTheirLanguageThenTheSameLanguageThenEnglish() throws Exception {
    Files.createDirectories(dir.resolve("lang"));
    Files.writeString(
        dir.resolve("lang/de_de.yml"),
        "status:\n  header: \"<gold>Seasons <version></gold> <gray>auf <platform></gray>\"\n");
    Messages messages = Messages.load(dir);
    Message english = messages.get("status.header", "version", "1.12.0", "platform", "Paper");

    assertThat(Messages.plain(english.in("de_de"))).isEqualTo("Seasons 1.12.0 auf Paper");
    assertThat(Messages.plain(english.in("de_AT"))).isEqualTo("Seasons 1.12.0 auf Paper");
    assertThat(english.in("fr_fr").template()).isEqualTo(english.template());
    // English readers never get the pseudo-locale as "the same language".
    assertThat(english.in("en_us").template()).isEqualTo(english.template());
    assertThat(messages.locales()).contains("de_de", PseudoLocale.LOCALE);
  }

  @Test
  void aLineTheServerChangedIsShownAsWrittenToEveryone() throws Exception {
    Messages.load(dir);
    String file = Files.readString(dir.resolve("messages.yml"));
    String english = Messages.defaults().get("status.header").template();
    Files.writeString(
        dir.resolve("messages.yml"),
        file.replace(english.replace("\"", "\\\""), "Example SMP <version> <platform>"));
    Files.createDirectories(dir.resolve("lang"));
    Files.writeString(
        dir.resolve("lang/de_de.yml"), "status:\n  header: \"Seasons <version> auf <platform>\"\n");
    Message line = Messages.load(dir).get("status.header", "version", "1", "platform", "Paper");

    assertThat(line.in("de_de").template()).isEqualTo("Example SMP <version> <platform>");
    assertThat(line.in(PseudoLocale.LOCALE).template())
        .isEqualTo("Example SMP <version> <platform>");
  }

  @Test
  void aTranslationThatLosesAPlaceholderOrAClickIsLeftOutAndSaidSo() {
    Map<String, String> english =
        Map.of(
            "a", "<gray>Hi <name></gray>",
            "b", "<click:run_command:'/hof'>Go</click>");
    Map<String, String> german =
        Map.of("a", "<red>Hallo</red>", "b", "<click:run_command:'/hof'>Los</click>", "c", "x");
    List<String> problems = Translations.check("lang/de_de.yml", english, german);
    assertThat(problems).hasSize(2);
    assertThat(problems.get(0)).contains(" a ").contains("<name>");
    assertThat(problems.get(1)).contains(" c isn't a line");
    assertThat(Translations.matches(english.get("b"), german.get("b"))).isTrue();
    assertThat(Translations.coverage(english, german)).isEqualTo(100);
  }

  @Test
  void thePseudoLocaleAccentsTextButKeepsTagsAndPlaceholders() {
    String pseudo = PseudoLocale.of("<gray>Season <season> is on</gray>");
    assertThat(pseudo).contains("<gray>", "<season>", "</gray>").contains("Šéáš");
    assertThat(pseudo.length()).isGreaterThan("<gray>Season <season> is on</gray>".length());
    assertThat(Translations.matches("<gray>Season <season> is on</gray>", pseudo)).isTrue();
  }

  @Test
  void linesKeepEachLanguage() {
    Message a = new Message("Hi <n>", Map.of("n", "Alex"), Map.of("de_de", "Hallo <n>"));
    Message b = new Message("Bye", Map.of());
    Message both = Message.lines(List.of(a, b));
    assertThat(Messages.plain(both.in("de_de"))).isEqualTo("Hallo AlexBye");
    assertThat(Messages.plain(both)).isEqualTo("Hi AlexBye");
  }
}
