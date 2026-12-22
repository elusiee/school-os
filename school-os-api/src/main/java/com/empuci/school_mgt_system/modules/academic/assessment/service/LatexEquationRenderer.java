package com.empuci.school_mgt_system.modules.academic.assessment.service;

import org.scilab.forge.jlatexmath.TeXConstants;
import org.scilab.forge.jlatexmath.TeXFormula;
import org.scilab.forge.jlatexmath.TeXIcon;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;

@Component
public class LatexEquationRenderer {

    private static final int MAX_FORMULA_LENGTH = 2_048;
    private static final int FONT_SIZE = 18;
    private static final int MAX_IMAGE_WIDTH = 2_400;
    private static final int MAX_IMAGE_HEIGHT = 700;

    public byte[] renderPng(String latex) {
        if (latex == null || latex.isBlank() || latex.length() > MAX_FORMULA_LENGTH) {
            throw new IllegalArgumentException("Equation is empty or exceeds the supported length.");
        }

        TeXFormula formula = new TeXFormula(latex);
        TeXIcon icon = formula.createTeXIcon(TeXConstants.STYLE_DISPLAY, FONT_SIZE);
        icon.setInsets(new java.awt.Insets(4, 4, 4, 4));
        int width = icon.getIconWidth();
        int height = icon.getIconHeight();
        if (width <= 0 || height <= 0 || width > MAX_IMAGE_WIDTH || height > MAX_IMAGE_HEIGHT) {
            throw new IllegalArgumentException("Equation exceeds the supported rendered dimensions.");
        }

        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            graphics.setColor(Color.BLACK);
            icon.paintIcon(null, graphics, 0, 0);
        } finally {
            graphics.dispose();
        }

        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            if (!ImageIO.write(image, "png", output)) {
                throw new IllegalStateException("PNG equation output is unavailable.");
            }
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("The equation could not be rendered.", exception);
        }
    }

    public String renderDataUri(String latex) {
        return "data:image/png;base64," + Base64.getEncoder().encodeToString(renderPng(latex));
    }
}
