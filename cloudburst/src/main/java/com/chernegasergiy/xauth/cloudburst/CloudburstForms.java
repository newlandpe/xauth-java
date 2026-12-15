package com.chernegasergiy.xauth.cloudburst;

import com.chernegasergiy.xauth.common.form.XAuthForm;
import cn.nukkit.Player;
import cn.nukkit.form.element.ElementInput;
import cn.nukkit.form.element.ElementLabel;
import cn.nukkit.form.element.ElementToggle;
import cn.nukkit.form.response.FormResponseCustom;
import cn.nukkit.form.window.FormWindowCustom;

/**
 * Renders {@link XAuthForm}s with the Cloudburst Nukkit form API.
 */
final class CloudburstForms {

    private CloudburstForms() {
    }

    static void send(Player player, XAuthForm form) {
        FormWindowCustom window = new FormWindowCustom(form.title());
        for (XAuthForm.Element element : form.elements()) {
            switch (element) {
                case XAuthForm.Label label -> window.addElement(new ElementLabel(label.text()));
                case XAuthForm.Input input -> window.addElement(new ElementInput(input.label(), input.placeholder()));
                case XAuthForm.Toggle toggle -> window.addElement(new ElementToggle(toggle.label(), toggle.defaultValue()));
            }
        }
        window.addHandler((target, formId) -> {
            FormResponseCustom response = window.getResponse();
            if (window.wasClosed() || response == null) {
                form.close(new CloudburstPlayer(target));
            } else {
                form.submit(new CloudburstPlayer(target), response::getResponse);
            }
        });
        player.showFormWindow(window);
    }
}
