# Third-party assets

## 3D body model

The muscle and skeleton meshes in `shared/src/commonMain/composeResources/files/body/` are derived from:

- **Z-Anatomy**, the libre 3D atlas of anatomy, CC BY-SA 4.0: https://github.com/Z-Anatomy/Models-of-human-anatomy
- **BodyParts3D**, © The Database Center for Life Science, CC BY-SA 2.1 JP: https://dbarchive.biosciencedbc.jp/en/bodyparts3d/
- GLB conversion: **anatomy-explorer**: https://github.com/ArianArsenal/anatomy-explorer
- Rigging, shape keys, joint / attachment / grip estimates and motion clips: **Dynamic Human Anatomy Engine** contributors, CC BY-SA 4.0

Changes made for aznd: three levels of detail (Low, Medium, High; Ultra is High subdivided at load time), muscles,
tendons and bands added from Z-Anatomy, many muscles, borders and attachments reshaped, shapes for muscle growth, the
deltoid, pectoralis major and trapezius split into regions, skin weights re-sampled, and a binary export format. These
derived files (`body_*.bin`) are licensed under CC BY-SA 4.0, the same as their source.
The app's code is licensed separately under the AGPL-3.0 (see `LICENSE`).

## Rendering

- **Google Filament**, physically based real-time renderer, Apache-2.0: https://github.com/google/filament
- **filament-kmp** (`io.github.erkko68:filament`), Kotlin Multiplatform bindings for Filament, Apache-2.0: https://github.com/erkko68/filament-kmp
