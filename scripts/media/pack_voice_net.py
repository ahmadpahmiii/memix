#!/usr/bin/env python3
"""Packs the voice half of Spleeter's two-stem model (Deezer, MIT) into the file the app's VoiceNet reads (L-61, engine/video/licenses/voice_net.md).

    pip install tensorflow-cpu "numpy<2.4"
    python3 -I scripts/media/pack_voice_net.py <folder>/spleeter/pretrained_models/2stems/model \\
        engine/video/src/commonMain/composeResources/files/voice_net.bin

The first argument is the checkpoint in the unpacked `lite-spleeter` 2.1.0 wheel from PyPI. Little-endian; six layers down, then six up, each: inputs and outputs (int32), what one step of a
weight is worth (float32), one bias, scale and shift per output (float32), then the weights, one byte each, [output][input][row][column]. Then the last layer's two biases and its 4 x 4 weights
(float32). Each layer's normalizing is folded into its scale and shift, and one byte a weight costs no quality that could be measured.
"""

import sys

import numpy as np
import tensorflow as tf


def main(checkpoint: str, target: str) -> None:
    reader = tf.train.load_checkpoint(checkpoint)

    def weights(layer: str, index: int, part: str) -> np.ndarray:
        return reader.get_tensor(f"{layer}{f'_{index}' if index else ''}/{part}")

    with open(target, "wb") as out:
        for layer, first_norm, axes in (("conv2d", 0, (3, 2, 0, 1)), ("conv2d_transpose", 6, (2, 3, 0, 1))):
            for index in range(6):
                kernel = weights(layer, index, "kernel").transpose(axes)
                gamma, beta, mean, variance = (weights("batch_normalization", first_norm + index, part) for part in ("gamma", "beta", "moving_mean", "moving_variance"))
                scale = gamma / np.sqrt(variance + 1e-3)
                step = np.abs(kernel).max() / 127
                out.write(np.array([kernel.shape[1], kernel.shape[0]], "<i4").tobytes())
                out.write(np.array([step], "<f4").tobytes())
                for values in (weights(layer, index, "bias"), scale, beta - mean * scale):
                    out.write(values.astype("<f4").tobytes())
                out.write(np.round(kernel / step).astype(np.int8).tobytes())
        out.write(weights("conv2d", 6, "bias").astype("<f4").tobytes())
        out.write(weights("conv2d", 6, "kernel")[:, :, 0, :].transpose(2, 0, 1).astype("<f4").tobytes())


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(sys.argv[1], sys.argv[2])
