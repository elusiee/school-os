package com.empuci.school_mgt_system.modules.academic.assessment.service;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LatexEquationRendererTest {

    private final LatexEquationRenderer renderer = new LatexEquationRenderer();

    @Test
    void rendersFormulaToBoundedPng() throws IOException {
        byte[] png = renderer.renderPng("\\frac{x^2}{2}");

        assertThat(png).startsWith(
                new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0d, 0x0a, 0x1a, 0x0a});
        var image = ImageIO.read(new ByteArrayInputStream(png));
        assertThat(image).isNotNull();
        assertThat(image.getWidth()).isBetween(1, 2_400);
        assertThat(image.getHeight()).isBetween(1, 700);
    }

    @Test
    void rejectsEquationsExceedingTheInputBound() {
        assertThatThrownBy(() -> renderer.renderPng("x".repeat(2_049)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("supported length");
    }
}
