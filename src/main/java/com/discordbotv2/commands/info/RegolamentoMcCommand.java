package com.discordbotv2.commands.info;

import com.discordbotv2.commands.AbstractCommand;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.DefaultMemberPermissions;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import net.dv8tion.jda.api.interactions.components.buttons.Button;

public class RegolamentoMcCommand extends AbstractCommand {

    @Override public String name() { return "regolamentomc"; }
    @Override public String description() { return "Invia il regolamento del server Minecraft (solo admin)"; }
    @Override public String category() { return "Info"; }

    @Override
    public SlashCommandData build() {
        return Commands.slash(name(), description())
                .setDefaultPermissions(DefaultMemberPermissions.enabledFor(Permission.ADMINISTRATOR));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        EmbedBuilder eb = new EmbedBuilder()
                .setTitle("⛏️ REGOLE UFFICIALI DELL'SMP")
                .setColor(BOT_COLOR)
                .setDescription(
                        "> **⚠️ ATTENZIONE:** *La mancata osservanza delle regole comporterà la sospensione o il ban dal server.*\n\n" +
                        "### ⚔️ PvP & Fair Play\n" +
                        "• **No NAKED / Spawn Kill:** Vietato uccidere ripetutamente player appena spawnati o senza armatura *(consentito solo se cercano di UCCIDERTI)*.\n" +
                        "• **No Griefing**\n" +
                        "• **No Combat-Logging**\n" +
                        "• **No Cristal PvP**\n" +
                        "• **No Elytra Mace**\n\n" +
                        "### 🏡 Home & Basi\n" +
                        "• Le basi dovranno essere costruite il più vicino possibile allo spawn.\n\n" +
                        "### ⚙️ Farm & Redstone\n" +
                        "• **Farm AFK:** Consentite solo se approvate dallo staff e prive di impatti sulle prestazioni.\n" +
                        "• Evita clock infiniti, macchine inutili o sistemi che causano lag.\n" +
                        "• **Zero tolleranza** per le *Lag Machine* e strutture create per rallentare il server.\n\n" +
                        "### 🛡️ Item Limitati\n" +
                        "• **Le Mace:** Crafting limitato a 4 per SMP. È vietato nasconderle o metterle nell'Ender Chest (devono essere sempre nell'inventario).\n" +
                        "• *Nota:* Le mazze hanno ricevuto un nerf del cooldown di 45 secondi per colpo.\n\n" +
                        "### 🔒 Accordi & Sicurezza\n" +
                        "• **Password e Account:** Non condividere mai il tuo account con nessuno. Sei responsabile di ciò che accade sul tuo profilo.\n\n" +
                        "### 🚫 Comportamenti Vietati\n" +
                        "• **Cheat & Mod Illegali:** Hack client, autoclicker, x-ray e qualsiasi modifica sleale sono vietate.\n" +
                        "• *Nota ban:* Per rendere un ban valido, ogni caso di cheat deve essere registrato (screen/video)."
                )
                .setFooter("by DiscordBotV2");

        Button siteBtn = Button.link("https://lagiungla.com/", "⛏️ Sito Ufficiale");

        event.getChannel().sendMessageEmbeds(eb.build())
                .addActionRow(siteBtn)
                .queue();
        success(event, "Regolamento Minecraft inviato.");
    }
}