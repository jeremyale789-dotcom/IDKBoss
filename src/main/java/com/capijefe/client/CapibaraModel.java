package com.capijefe.client;

import com.capijefe.CapiJefe;
import com.capijefe.CapibaraEntity;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Capibara con articulaciones: cintura, pecho, cuello, mandíbula, orejas, hombros, codos, muñecas, caderas, rodillas y tobillos. */
public class CapibaraModel extends HierarchicalModel<CapibaraEntity> {
    public static final ModelLayerLocation CAPA = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(CapiJefe.ID, "capibara"), "main");
    private final ModelPart raiz, cintura, pecho, cabeza, mandibula, orejaD, orejaI;
    private final ModelPart hombroD, hombroI, codoD, codoI, munecaD, munecaI;
    private final ModelPart musloD, musloI, rodillaD, rodillaI, tobilloD, tobilloI;

    public CapibaraModel(ModelPart raiz) {
        this.raiz = raiz;
        cintura = raiz.getChild("cintura");
        pecho = cintura.getChild("pecho");
        cabeza = pecho.getChild("cabeza");
        mandibula = cabeza.getChild("mandibula");
        orejaD = cabeza.getChild("orejaD");
        orejaI = cabeza.getChild("orejaI");
        hombroD = pecho.getChild("hombroD");
        hombroI = pecho.getChild("hombroI");
        codoD = hombroD.getChild("codo");
        codoI = hombroI.getChild("codo");
        munecaD = codoD.getChild("muneca");
        munecaI = codoI.getChild("muneca");
        musloD = raiz.getChild("musloD");
        musloI = raiz.getChild("musloI");
        rodillaD = musloD.getChild("rodilla");
        rodillaI = musloI.getChild("rodilla");
        tobilloD = rodillaD.getChild("tobillo");
        tobilloI = rodillaI.getChild("tobillo");
    }

    public static LayerDefinition crear() {
        MeshDefinition malla = new MeshDefinition();
        PartDefinition r = malla.getRoot();
        PartDefinition cintura = r.addOrReplaceChild("cintura", CubeListBuilder.create()
                .texOffs(120, 0).addBox(-15, -10, -9, 30, 10, 18), PartPose.offset(0, -8, 0));
        PartDefinition pecho = cintura.addOrReplaceChild("pecho", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-20, -24, -10, 40, 24, 20), PartPose.offset(0, -10, 0));
        PartDefinition cabeza = pecho.addOrReplaceChild("cabeza", CubeListBuilder.create()
                .texOffs(0, 44).addBox(-9, -14, -10, 18, 16, 18)
                .texOffs(72, 44).addBox(-7, -10, -18, 14, 10, 8), PartPose.offset(0, -24, -2));
        cabeza.addOrReplaceChild("mandibula", CubeListBuilder.create()
                .texOffs(72, 44).addBox(-6, 0, -8, 12, 3, 8), PartPose.offset(0, 0, -10));
        cabeza.addOrReplaceChild("orejaD", CubeListBuilder.create()
                .texOffs(116, 44).addBox(-2, -5, -1.5f, 4, 5, 3), PartPose.offset(-7, -14, 3.5f));
        cabeza.addOrReplaceChild("orejaI", CubeListBuilder.create()
                .texOffs(116, 44).addBox(-2, -5, -1.5f, 4, 5, 3), PartPose.offset(7, -14, 3.5f));
        for (int lado = -1; lado <= 1; lado += 2) {
            String s = lado < 0 ? "D" : "I";
            PartDefinition hombro = pecho.addOrReplaceChild("hombro" + s, CubeListBuilder.create()
                    .texOffs(72, 84).addBox(-7, -6, -8, 14, 20, 16), PartPose.offset(lado * 27, -18, 0));
            PartDefinition codo = hombro.addOrReplaceChild("codo", CubeListBuilder.create()
                    .texOffs(132, 84).addBox(-8, 0, -9, 16, 16, 18), PartPose.offset(0, 14, 0));
            codo.addOrReplaceChild("muneca", CubeListBuilder.create()
                    .texOffs(0, 120).addBox(-7.5f, 0, -8, 15, 12, 16), PartPose.offset(0, 16, 0));
            PartDefinition muslo = r.addOrReplaceChild("muslo" + s, CubeListBuilder.create()
                    .texOffs(130, 44).addBox(-7, 0, -7, 14, 13, 14), PartPose.offset(lado * 9, -8, 0));
            PartDefinition rodilla = muslo.addOrReplaceChild("rodilla", CubeListBuilder.create()
                    .texOffs(130, 44).addBox(-7, 0, -7, 14, 13, 14), PartPose.offset(0, 13, 0));
            rodilla.addOrReplaceChild("tobillo", CubeListBuilder.create()
                    .texOffs(0, 84).addBox(-8, 0, -12, 16, 6, 20), PartPose.offset(0, 13, 0));
        }
        return LayerDefinition.create(malla, 256, 256);
    }

    @Override
    public ModelPart root() { return raiz; }

    private void hombros(float x) { hombroD.xRot = x; hombroI.xRot = x; }
    private void codos(float x) { codoD.xRot = x; codoI.xRot = x; }
    private void inclinar(float x) { cintura.xRot = x * 0.4f; pecho.xRot = x * 0.6f; }
    private void agacharse(float k) { // caderas hacia delante y rodillas dobladas
        musloD.xRot = -0.6f * k; musloI.xRot = -0.6f * k;
        rodillaD.xRot = 1.1f * k; rodillaI.xRot = 1.1f * k;
        tobilloD.xRot = -0.5f * k; tobilloI.xRot = -0.5f * k;
    }

    @Override
    public void setupAnim(CapibaraEntity e, float paso, float fuerza, float edad, float giro, float inclinacion) {
        raiz.getAllParts().forEach(ModelPart::resetPose);
        float t = Math.max(0, edad - e.inicioAnimacion);
        float resp = Mth.sin(edad * 0.08f);
        int estado = e.estado();
        boolean quieto = fuerza < 0.05f;

        // cuello y cabeza siguen la mirada
        float g = Mth.clamp(giro, -110f, 110f); // la cabeza se adelanta al cuerpo y este la sigue
        cabeza.yRot = g * Mth.DEG_TO_RAD;
        cabeza.xRot = inclinacion * Mth.DEG_TO_RAD * 0.8f;
        cintura.yRot = g * Mth.DEG_TO_RAD * 0.22f;

        // reposo: respira (pecho y hombros), mueve las orejas, la mandíbula y las muñecas
        pecho.xRot = resp * 0.02f;
        pecho.y = resp * 0.4f;
        hombroD.zRot = 0.08f + resp * 0.03f;
        hombroI.zRot = -hombroD.zRot;
        codos(-0.25f - resp * 0.03f);
        munecaD.xRot = -0.1f + Mth.sin(edad * 0.05f) * 0.08f;
        munecaI.xRot = -0.1f + Mth.sin(edad * 0.05f + 2f) * 0.08f;
        munecaD.zRot = Mth.sin(edad * 0.07f) * 0.05f;
        munecaI.zRot = -Mth.sin(edad * 0.07f + 1f) * 0.05f;
        orejaD.zRot = 0.15f + Mth.sin(edad * 0.13f) * 0.12f;
        orejaI.zRot = -0.15f - Mth.sin(edad * 0.11f + 1f) * 0.12f;
        orejaD.xRot = Mth.sin(edad * 0.09f) * 0.05f;
        mandibula.xRot = 0.05f + resp * 0.03f;
        tobilloD.xRot = Mth.sin(edad * 0.04f) * 0.03f;

        // caminar: pisadas pesadas, rodillas y tobillos, codos que se doblan y torso que gira en contra
        float c = Mth.cos(paso * 0.5f) * fuerza, c2 = Mth.cos(paso * 0.5f + 1.2f) * fuerza;
        raiz.y = -Math.abs(Mth.cos(paso * 0.5f)) * fuerza * 1.6f;
        musloD.xRot = c; musloI.xRot = -c;
        rodillaD.xRot = Math.max(0, c2) * 1.2f; rodillaI.xRot = Math.max(0, -c2) * 1.2f;
        tobilloD.xRot = -rodillaD.xRot * 0.5f; tobilloI.xRot = -rodillaI.xRot * 0.5f;
        hombroD.xRot = -c * 0.7f; hombroI.xRot = c * 0.7f;
        codoD.xRot = -0.25f - Math.max(0, -c) * 0.7f; codoI.xRot = -0.25f - Math.max(0, c) * 0.7f;
        munecaD.xRot = -0.1f - Math.max(0, -c) * 0.4f; munecaI.xRot = -0.1f - Math.max(0, c) * 0.4f;
        cintura.yRot += c * 0.12f;
        pecho.yRot = -c * 0.2f + g * Mth.DEG_TO_RAD * 0.2f;
        pecho.zRot = Mth.sin(paso * 0.5f) * 0.05f * fuerza;
        cabeza.zRot = Mth.sin(paso * 0.5f) * 0.04f * fuerza;
        orejaD.xRot += -Math.abs(c) * 0.25f; orejaI.xRot = -Math.abs(c) * 0.25f;

        // gestos en reposo: se golpea el pecho con los puños y luego estira el cuello y mira alrededor
        if (estado == CapibaraEntity.REPOSO && quieto) {
            float ciclo = edad % 240f;
            if (ciclo < 60) {
                float k = Mth.sin(Mth.clamp(ciclo / 60f, 0, 1) * Mth.PI);
                float gp = Mth.sin(ciclo * 0.9f) * 0.5f + 0.5f;
                hombroD.xRot = -0.6f * k - gp * 0.25f * k; hombroD.yRot = -0.9f * k;
                codoD.xRot = -1.9f * k + gp * 0.35f * k; munecaD.xRot = -0.6f * k;
                hombroI.xRot = -0.6f * k - (1 - gp) * 0.25f * k; hombroI.yRot = 0.9f * k;
                codoI.xRot = -1.9f * k + (1 - gp) * 0.35f * k; munecaI.xRot = -0.6f * k;
                pecho.xRot = -0.25f * k - gp * 0.05f; cabeza.xRot = -0.3f * k; mandibula.xRot = 0.6f * k;
                rodillaD.xRot = 0.2f * k; rodillaI.xRot = 0.2f * k;
            } else if (ciclo > 120 && ciclo < 190) {
                float k = Mth.sin((ciclo - 120) / 70f * Mth.PI);
                float mira = Mth.sin((ciclo - 120) * 0.12f);
                cabeza.yRot += mira * 0.7f * k; cintura.yRot += mira * 0.25f * k; pecho.yRot += mira * 0.2f * k;
                cabeza.xRot += 0.15f * k;
                hombroD.zRot += 0.35f * k; hombroI.zRot -= 0.35f * k; // se encoge de hombros
                orejaD.zRot += 0.4f * k; orejaI.zRot -= 0.4f * k;
                mandibula.xRot += 0.2f * k;
            }
        }

        switch (estado) {
            case CapibaraEntity.PISO -> { // se agacha, clava las manos y arranca el suelo
                if (t < 26) {
                    float k = Math.min(1, t / 15);
                    inclinar(0.9f * k);
                    agacharse(k);
                    hombros(-1.1f * k);
                    codos(-0.4f * k);
                    munecaD.xRot = 0.6f * k; munecaI.xRot = 0.6f * k;
                    mandibula.xRot = 0.6f * k;
                    orejaD.zRot = 0.5f * k; orejaI.zRot = -0.5f * k;
                } else { // tira del suelo hacia arriba
                    inclinar(-0.4f);
                    hombros(-2.9f);
                    codos(-0.3f);
                    munecaD.xRot = -0.6f; munecaI.xRot = -0.6f;
                    musloD.xRot = 0; musloI.xRot = 0; rodillaD.xRot = 0.2f; rodillaI.xRot = 0.2f;
                    mandibula.xRot = 0.7f;
                }
            }
            case CapibaraEntity.APUNTAR -> { // rasca el suelo como un toro
                inclinar(0.6f);
                musloD.xRot = Mth.sin(t * 0.6f) * 0.5f - 0.2f;
                rodillaD.xRot = Math.max(0, -Mth.sin(t * 0.6f)) * 1.0f;
                tobilloD.xRot = Mth.sin(t * 0.6f) * 0.4f;
                hombros(0.3f);
                codos(-0.2f);
                cabeza.xRot = 0.5f;
                cabeza.yRot += Mth.sin(t * 0.5f) * 0.12f; // sacude la cabeza
                mandibula.xRot = 0.5f;
                orejaD.zRot = 0.8f; orejaI.zRot = -0.8f;
            }
            case CapibaraEntity.ESTAMPIDA -> {
                inclinar(1.0f);
                cabeza.xRot = -0.4f;
                float ciclo = t * 0.9f;
                raiz.y = -Math.abs(Mth.sin(ciclo)) * 2.5f;
                musloD.xRot = Mth.cos(ciclo) * 1.1f; musloI.xRot = -musloD.xRot;
                rodillaD.xRot = Math.max(0, -Mth.sin(ciclo)) * 1.5f; rodillaI.xRot = Math.max(0, Mth.sin(ciclo)) * 1.5f;
                tobilloD.xRot = -rodillaD.xRot * 0.4f; tobilloI.xRot = -rodillaI.xRot * 0.4f;
                hombroD.xRot = 0.4f + musloI.xRot * 0.6f; hombroI.xRot = 0.4f + musloD.xRot * 0.6f;
                codos(-0.9f);
                munecaD.xRot = -0.7f; munecaI.xRot = -0.7f;
                cintura.yRot = Mth.cos(ciclo) * 0.15f;
                pecho.yRot = -Mth.cos(ciclo) * 0.25f;
                cabeza.yRot += Mth.sin(ciclo * 2f) * 0.1f;
                mandibula.xRot = 0.45f;
                orejaD.zRot = 0.9f; orejaI.zRot = -0.9f; // orejas pegadas hacia atrás
            }
            case CapibaraEntity.AGARRE -> { // sujeta al jugador tendido: un puño en la cabeza y otro en los pies
                float yaw = CapibaraEntity.yawAgarre(e.getScale());
                float apreton = (Mth.sin(t * 0.35f) + 1) * 0.04f;
                hombros(-1.35f + apreton);
                hombroD.yRot = -yaw;
                hombroI.yRot = yaw;
                codos(0f);
                munecaD.xRot = -0.9f; munecaI.xRot = -0.9f; // los puños se cierran
                munecaD.zRot = 0.25f; munecaI.zRot = -0.25f;
                inclinar(-0.1f);
                pecho.yRot = 0f; pecho.zRot = 0f;
                cabeza.xRot = 0.4f;
                mandibula.xRot = 0.55f + apreton * 3f;
                musloD.zRot = -0.12f; musloI.zRot = 0.12f;
                rodillaD.xRot = 0.15f; rodillaI.xRot = 0.15f;
                orejaD.zRot = 0.6f; orejaI.zRot = -0.6f;
            }
            case CapibaraEntity.ATURDIDO -> { // mareado: se tambalea, los brazos cuelgan
                inclinar(0.7f);
                pecho.zRot = Mth.sin(t * 0.12f) * 0.12f;
                cintura.zRot = -Mth.sin(t * 0.12f) * 0.06f;
                cabeza.xRot = 0.5f;
                cabeza.zRot = Mth.sin(t * 0.25f) * 0.4f;
                hombroD.xRot = -0.45f + Mth.sin(t * 0.17f) * 0.15f; hombroI.xRot = -0.45f + Mth.sin(t * 0.17f + 2f) * 0.15f;
                codos(-0.3f);
                munecaD.xRot = Mth.sin(t * 0.3f) * 0.5f; munecaI.xRot = Mth.sin(t * 0.3f + 1f) * 0.5f;
                musloD.xRot = -0.2f + Mth.sin(t * 0.12f) * 0.1f; musloI.xRot = -0.2f - Mth.sin(t * 0.12f) * 0.1f;
                rodillaD.xRot = 0.5f; rodillaI.xRot = 0.5f;
                mandibula.xRot = 0.4f + Mth.sin(t * 0.2f) * 0.1f;
                orejaD.zRot = 0.7f; orejaI.zRot = -0.7f;
            }
            case CapibaraEntity.SALTO -> {
                hombros(-3.0f);
                codos(-0.2f);
                munecaD.xRot = -0.5f; munecaI.xRot = -0.5f;
                musloD.xRot = -0.9f; musloI.xRot = -0.9f;
                rodillaD.xRot = 1.4f; rodillaI.xRot = 1.4f;
                tobilloD.xRot = -0.6f; tobilloI.xRot = -0.6f;
                mandibula.xRot = 0.7f;
                orejaD.zRot = 0.9f; orejaI.zRot = -0.9f;
            }
            case CapibaraEntity.ROMPER, CapibaraEntity.PARED -> { // los dos puños arriba y golpe al piso
                float f = (t % 20) / 20;
                float brazo = f < 0.6f ? Mth.lerp(f / 0.6f, -0.4f, -3.1f)
                        : f < 0.72f ? Mth.lerp((f - 0.6f) / 0.12f, -3.1f, -0.2f) : -0.2f;
                hombros(brazo);
                codos(f < 0.6f ? Mth.lerp(f / 0.6f, -0.3f, -0.9f) : -0.1f);
                munecaD.xRot = f < 0.6f ? -0.4f : 0.6f; munecaI.xRot = munecaD.xRot;
                inclinar(f < 0.6f ? -0.4f * (f / 0.6f) : f < 0.72f ? 1.2f : 0.8f);
                agacharse(f < 0.6f ? 0.2f : 0.6f);
                raiz.y = f >= 0.6f && f < 0.8f ? 2.5f : 0f; // se hunde al golpear
                cabeza.xRot = f >= 0.6f ? -0.3f : 0f;
                mandibula.xRot = f < 0.72f ? 0.8f : 0.2f;
                orejaD.zRot = f < 0.72f ? 0.3f : 0.9f; orejaI.zRot = -orejaD.zRot;
            }
            case CapibaraEntity.POCION -> { // se bebe la poción
                float k = Math.min(1, t / 15);
                hombroD.xRot = -2.0f * k;
                hombroD.yRot = -0.3f * k;
                codoD.xRot = -1.7f * k;       // la mano llega a la boca
                munecaD.xRot = -0.8f * k;
                hombroI.xRot = -0.3f;
                cabeza.xRot = -0.5f * k;
                inclinar(-0.25f * k);
                mandibula.xRot = 0.6f * k;
                if (t > 40) { // crece y se llena de fuerza
                    inclinar(-0.5f);
                    float tembl = Mth.sin(t * 1.3f) * 0.04f;
                    hombroI.zRot = -0.9f + tembl; hombroD.zRot = 0.9f - tembl;
                    hombroD.xRot = -0.4f; hombroD.yRot = 0; codoD.xRot = -0.3f; munecaD.xRot = 0;
                    munecaD.zRot = 0.4f; munecaI.zRot = -0.4f;
                    mandibula.xRot = 0.9f;
                    raiz.y = tembl * 8f;
                }
            }
            case CapibaraEntity.INVOCAR -> { // brazos al cielo, las muñecas conjuran
                hombros(-2.6f + Mth.sin(t * 0.4f) * 0.2f);
                codos(-0.4f + Mth.sin(t * 0.8f) * 0.15f);
                munecaD.xRot = Mth.sin(t * 0.9f) * 0.5f; munecaI.xRot = -munecaD.xRot;
                munecaD.zRot = Mth.sin(t * 0.6f) * 0.4f; munecaI.zRot = -munecaD.zRot;
                inclinar(-0.45f);
                cabeza.xRot = -0.4f;
                mandibula.xRot = 0.8f;
                orejaD.zRot = 0.2f; orejaI.zRot = -0.2f;
            }
            case CapibaraEntity.TNT -> { // mete la mano al bolsillo, saca la TNT y la lanza
                if (t < 12) {
                    hombroD.xRot = -0.5f * (t / 12f);
                    hombroD.zRot = 0.8f * (t / 12f);
                    codoD.xRot = -1.4f * (t / 12f);
                    munecaD.xRot = 0.8f * (t / 12f);
                    inclinar(0.25f);
                    cabeza.yRot += 0.3f;
                } else {
                    float lanza = Math.min(1, (t - 12) / 6f);
                    hombros(-0.5f - 2.1f * lanza);
                    codos(-0.2f);
                    munecaD.xRot = 0.5f; munecaI.xRot = 0.5f;
                    inclinar(-0.45f * lanza);
                }
                mandibula.xRot = 0.3f;
            }
            case CapibaraEntity.LANZAR -> {
                if (t < 25) {
                    float k = Math.min(1, t / 20);
                    hombros(-0.8f - 2.4f * k);
                    codos(-0.3f - 0.6f * k);
                    munecaD.xRot = -0.4f * k; munecaI.xRot = -0.4f * k;
                    inclinar(-0.3f * k);
                    agacharse(0.3f * k);
                } else {
                    hombros(-0.9f);
                    codos(-0.1f);
                    munecaD.xRot = 0.6f; munecaI.xRot = 0.6f;
                    inclinar(0.8f);
                    musloD.xRot = -0.3f; musloI.xRot = 0.3f;
                }
                mandibula.xRot = 0.5f;
            }
            default -> { }
        }
        hablar(e, estado, edad);
    }

    /** Mientras dice una frase: la mandíbula sigue las sílabas, la cabeza asiente y el cuerpo se inclina como si gritara. */
    private void hablar(CapibaraEntity e, int estado, float edad) {
        int v = e.voz();
        int tono = v & 3;
        if (tono == 0) return;
        float tv = Math.max(0, edad - e.inicioVoz);
        float env = Math.min(1f, tv / 6f);
        float silaba = Mth.sin(tv * 1.1f) * Mth.sin(tv * 0.43f + 1f);
        float sil = Math.abs(silaba);
        float inte = tono == 3 ? 1f : tono == 2 ? 0.65f : 0.35f;
        mandibula.xRot = 0.08f + sil * (0.25f + 0.5f * inte) * env;
        cabeza.xRot += (Mth.sin(tv * 0.55f) * 0.1f - 0.12f * inte) * env;
        float lean = (0.15f + 0.45f * inte) * env + silaba * 0.08f * inte;
        cintura.xRot += lean * 0.4f;
        pecho.xRot += lean * 0.6f;
        orejaD.zRot = Mth.lerp(env, orejaD.zRot, 0.3f + 0.5f * inte);
        orejaI.zRot = -orejaD.zRot;

        boolean libre = estado == CapibaraEntity.ESPERA || estado == CapibaraEntity.INTRO
                || estado == CapibaraEntity.REPOSO || estado == CapibaraEntity.MOVERSE;
        if (!libre) return;
        if (tono == 3) { // gritando: los dos puños suben y bajan al ritmo de las palabras
            float golpe = Mth.sin(tv * 0.55f) * 0.5f;
            hombroD.xRot = Mth.lerp(env, hombroD.xRot, -0.9f + golpe);
            hombroI.xRot = Mth.lerp(env, hombroI.xRot, -0.9f - golpe);
            hombroD.yRot = Mth.lerp(env, hombroD.yRot, -0.35f);
            hombroI.yRot = Mth.lerp(env, hombroI.yRot, 0.35f);
            codoD.xRot = Mth.lerp(env, codoD.xRot, -1.2f);
            codoI.xRot = Mth.lerp(env, codoI.xRot, -1.2f);
            munecaD.xRot = Mth.lerp(env, munecaD.xRot, -0.6f);
            munecaI.xRot = Mth.lerp(env, munecaI.xRot, -0.6f);
            raiz.y -= sil * 1.2f * env;
        } else if (tono == 2) { // desafiante: pecho afuera y señala hacia delante
            hombroD.xRot = Mth.lerp(env, hombroD.xRot, -1.2f + Mth.sin(tv * 0.3f) * 0.2f);
            hombroD.yRot = Mth.lerp(env, hombroD.yRot, -0.15f);
            codoD.xRot = Mth.lerp(env, codoD.xRot, -0.5f);
            hombroI.zRot = Mth.lerp(env, hombroI.zRot, -0.4f);
            pecho.xRot -= 0.12f * env;
        } else { // resignado: encoge los hombros y despacha con la mano
            hombroD.xRot = Mth.lerp(env, hombroD.xRot, -0.6f);
            codoD.xRot = Mth.lerp(env, codoD.xRot, -1.2f);
            munecaD.zRot = Mth.lerp(env, munecaD.zRot, Mth.sin(tv * 0.3f) * 0.6f);
            hombroD.zRot += 0.25f * env;
            hombroI.zRot -= 0.25f * env;
            cabeza.zRot += Mth.sin(tv * 0.2f) * 0.12f * env;
        }
    }
}
