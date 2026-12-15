package com.chernegasergiy.xauth.nukkit;

import com.chernegasergiy.xauth.common.form.XAuthForm;
import org.powernukkitx.Player;
import org.powernukkitx.form.window.CustomForm;

/**
 * Renders {@link XAuthForm}s with the PowerNukkitX form API.
 */
final class NukkitForms {

    private NukkitForms() {
    }

    static void send(Player player, XAuthForm form) {
        CustomForm window = new CustomForm(form.title());
        for (XAuthForm.Element element : form.elements()) {
            switch (element) {
                case XAuthForm.Label label -> window.addLabel(label.text());
                case XAuthForm.Input input -> window.addInput(input.label(), input.placeholder());
                case XAuthForm.Toggle toggle -> window.addToggle(toggle.label(), toggle.defaultValue());
            }
        }
        window.onSubmit((target, response) -> form.submit(new NukkitPlayer(target), response::getResponse));
        window.onClose(target -> form.close(new NukkitPlayer(target)));
        window.onCancel((target, reason) -> form.close(new NukkitPlayer(target)));
        window.send(player);
    }
}
