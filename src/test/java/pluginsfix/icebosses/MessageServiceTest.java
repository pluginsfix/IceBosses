package pluginsfix.icebosses;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import pluginsfix.icebosses.config.MessageService;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MessageServiceTest {

    @Test
    void parsesHexAndLegacyWithoutItalic() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("prefix", "&#5CE1E6&lIceBosses &8» &f");
        yaml.set("commands.reload", "{prefix}&#55FF55Reloaded {count}");

        MessageService service = new MessageService(yaml);
        Component result = service.format("commands.reload", Map.of("count", "2"));

        assertThat(result.decoration(TextDecoration.ITALIC)).isEqualTo(TextDecoration.State.FALSE);
        assertThat(service.getRaw("commands.reload")).contains("{prefix}");
    }
}
