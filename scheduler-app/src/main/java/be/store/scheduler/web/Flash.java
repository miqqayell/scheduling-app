package be.store.scheduler.web;

import org.springframework.web.servlet.mvc.support.RedirectAttributes;

public final class Flash {

    private Flash() {
    }

    public static void success(RedirectAttributes attributes, String messageKey, Object argument) {
        attributes.addFlashAttribute("flashKey", messageKey);
        attributes.addFlashAttribute("flashArg", argument == null ? "" : argument);
        attributes.addFlashAttribute("flashType", "success");
    }

    public static void error(RedirectAttributes attributes, String messageKey) {
        attributes.addFlashAttribute("flashKey", messageKey);
        attributes.addFlashAttribute("flashArg", "");
        attributes.addFlashAttribute("flashType", "danger");
    }
}
