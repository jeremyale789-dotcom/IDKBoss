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

public class CapibaraModel extends HierarchicalModel<CapibaraEntity> {
    public static final ModelLayerLocation CAPA = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(CapiJefe.ID, "capibara"), "main");
    private final ModelPart raiz, torso, cabeza, brazoD, brazoI, piernaD, piernaI;

    public CapibaraModel(ModelPart raiz) {
        this.raiz = raiz;
        torso = raiz.getChild("torso");
        cabeza = torso.getChild("cabeza");
        brazoD = torso.getChild("brazoD");
        brazoI = torso.getChild("brazoI");
        piernaD = raiz.getChild("piernaD");
        piernaI = raiz.getChild("piernaI");
    }

    public static LayerDefinition crear() {
        MeshDefinition malla = new MeshDefinition();
        PartDefinition r = malla.getRoot();
        PartDefinition torso = r.addOrReplaceChild("torso", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-20, -34, -10, 40, 24, 20)
                .texOffs(120, 0).addBox(-15, -10, -9, 30, 10, 18), PartPose.offset(0, -8, 0));
        PartDefinition cabeza = torso.addOrReplaceChild("cabeza", CubeListBuilder.create()
                .texOffs(0, 44).addBox(-9, -14, -10, 18, 16, 18)
                .texOffs(72, 44).addBox(-7, -10, -18, 14, 10, 8)
                .texOffs(116, 44).addBox(-9, -19, 2, 4, 5, 3)
                .texOffs(116, 44).addBox(5, -19, 2, 4, 5, 3), PartPose.offset(0, -34, -2));
        for (int lado = -1; lado <= 1; lado += 2) {
            torso.addOrReplaceChild(lado < 0 ? "brazoD" : "brazoI", CubeListBuilder.create()
                    .texOffs(72, 84).addBox(-7, -6, -8, 14, 20, 16)
                    .texOffs(132, 84).addBox(-8, 14, -9, 16, 16, 18)
                    .texOffs(0, 120).addBox(-7.5f, 30, -8, 15, 12, 16), PartPose.offset(lado * 27, -28, 0));
            r.addOrReplaceChild(lado < 0 ? "piernaD" : "piernaI", CubeListBuilder.create()
                    .texOffs(130, 44).addBox(-7, 0, -7, 14, 26, 14)
                    .texOffs(0, 84).addBox(-8, 26, -12, 16, 6, 20), PartPose.offset(lado * 9, -8, 0));
        }
        return LayerDefinition.create(malla, 256, 256);
    }

    @Override
    public ModelPart root() { return raiz; }

    @Override
    public void setupAnim(CapibaraEntity e, float paso, float fuerza, float edad, float giro, float inclinacion) {
        raiz.getAllParts().forEach(ModelPart::resetPose);
        float t = Math.max(0, edad - e.inicioAnimacion);
        cabeza.yRot = giro * Mth.DEG_TO_RAD;
        cabeza.xRot = inclinacion * Mth.DEG_TO_RAD;
        float zancada = Mth.cos(paso * 0.5f) * fuerza;
        piernaD.xRot = zancada;
        piernaI.xRot = -zancada;
        brazoD.xRot = -zancada * 0.7f;
        brazoI.xRot = zancada * 0.7f;
        torso.zRot = Mth.sin(paso * 0.5f) * 0.06f * fuerza;
        // respiración
        brazoD.zRot = 0.08f + Mth.sin(edad * 0.08f) * 0.04f;
        brazoI.zRot = -brazoD.zRot;

        switch (e.estado()) {
            case CapibaraEntity.PISO -> { // clava las manos y arranca el suelo
                if (t < 26) {
                    float k = Math.min(1, t / 15);
                    torso.xRot = 0.8f * k;
                    brazos(-1.1f * k);
                } else {
                    torso.xRot = -0.25f;
                    brazos(-2.9f);
                }
            }
            case CapibaraEntity.APUNTAR -> { // rasca el suelo
                torso.xRot = 0.5f;
                piernaD.xRot = Mth.sin(t * 0.6f) * 0.5f;
                brazos(0.4f);
            }
            case CapibaraEntity.ESTAMPIDA -> {
                torso.xRot = 0.75f;
                cabeza.xRot = -0.4f;
                piernaD.xRot = Mth.cos(t * 0.9f) * 1.1f;
                piernaI.xRot = -piernaD.xRot;
                brazoD.xRot = 0.6f + piernaI.xRot * 0.5f;
                brazoI.xRot = 0.6f + piernaD.xRot * 0.5f;
            }
            case CapibaraEntity.AGARRE -> { // tira con ambos brazos
                float tiron = (Mth.sin(t * 0.35f) + 1) * 0.12f;
                brazos(-1.45f);
                brazoD.yRot = -0.45f + tiron;
                brazoI.yRot = 0.45f - tiron;
                torso.xRot = -0.08f;
            }
            case CapibaraEntity.ATURDIDO -> {
                torso.xRot = 0.45f;
                torso.zRot = Mth.sin(t * 0.12f) * 0.12f;
                cabeza.xRot = 0.5f;
                cabeza.zRot = Mth.sin(t * 0.25f) * 0.4f;
                brazos(-0.45f);
            }
            case CapibaraEntity.SALTO -> {
                brazos(-3.0f);
                piernaD.xRot = -0.6f;
                piernaI.xRot = -0.6f;
            }
            case CapibaraEntity.ROMPER, CapibaraEntity.PARED -> { // los dos puños arriba y golpe al piso
                float f = (t % 20) / 20;
                float brazo = f < 0.6f ? Mth.lerp(f / 0.6f, -0.4f, -3.1f)
                        : f < 0.72f ? Mth.lerp((f - 0.6f) / 0.12f, -3.1f, -0.2f) : -0.2f;
                brazos(brazo);
                torso.xRot = f < 0.6f ? -0.3f * (f / 0.6f) : f < 0.72f ? 0.8f : 0.5f;
                cabeza.xRot = torso.xRot > 0.4f ? -0.3f : 0f;
            }
            case CapibaraEntity.POCION -> { // se bebe la poción
                float k = Math.min(1, t / 15);
                brazoD.xRot = -2.3f * k;
                brazoD.yRot = 0.5f * k;
                brazoI.xRot = -0.3f;
                cabeza.xRot = -0.5f * k;
                torso.xRot = -0.15f * k;
                if (t > 40) {
                    torso.xRot = -0.3f;
                    brazoI.zRot = -0.9f;
                    brazoD.zRot = 0.9f;
                }
            }
            case CapibaraEntity.INVOCAR -> { // brazos al cielo
                brazos(-2.6f + Mth.sin(t * 0.4f) * 0.2f);
                torso.xRot = -0.25f;
                cabeza.xRot = -0.4f;
            }
            case CapibaraEntity.TNT -> { // saca TNT del bolsillo y la lanza
                if (t < 12) {
                    brazoD.xRot = -1.0f * (t / 12f);
                    brazoD.zRot = 0.8f * (t / 12f);
                    torso.xRot = 0.2f;
                } else {
                    brazos(-2.8f);
                    torso.xRot = -0.4f;
                }
            }
            case CapibaraEntity.LANZAR -> {
                float brazo = t < 25 ? -0.8f - Math.min(1, t / 20) * 2.4f : -0.9f;
                brazos(brazo);
                torso.xRot = t < 25 ? -0.3f : 0.5f;
            }
            default -> { }
        }
    }

    private void brazos(float x) {
        brazoD.xRot = x;
        brazoI.xRot = x;
    }
}
