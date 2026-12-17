/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.io.cpmfs;

import com.electronwill.nightconfig.core.Config;

import java.util.OptionalInt;

/**
 * CP/M Disk Parameter Block (DPB), plus the raw track length of the image.
 * <p>
 * In CP/M 2.2 and later, the BIOS gives the BDOS one DPB per drive type. The BDOS takes all disk geometry from it:
 * the size of blocks and extents, the number of blocks and directory entries, which blocks hold the directory, and
 * how many tracks are reserved for the system. A disk image can therefore only be read with the DPB of the system
 * that wrote it.
 * <p>
 * The BDOS gets some values in two forms, such as BSH and BLM, to avoid computing them on an 8-bit CPU. The
 * constructor checks the ranges of BSH, BLM and EXM from the CP/M 2.2 Alteration Guide, but not that BSH and BLM
 * agree; {@link #fromBSH} and {@link #fromBLM} derive one from the other. The fields CKS (directory
 * check vector size) and, in CP/M 3, PSH/PHM (physical sector size) are not needed to access an image and are not
 * stored. {@link #driveSpt} is not a DPB field; it gives the number of raw sectors per track in the image.
 *
 * @see <a href="http://www.gaby.de/cpm/manuals/archive/cpm22htm/ch6.htm">CP/M 2.2 Alteration Guide, section 6.10
 * "Disk Parameter Tables"</a>
 * @see <a href="https://www.seasip.info/Cpm/format22.html">CP/M 2.2 disc format</a>
 * @see <a href="https://www.idealine.info/sharpmz/succpminfo06.htm#bshblm">Sharp MZ CP/M disk parameters</a>
 */
public class DiskParameterBlock {

    /**
     * Raw sectors per track in the image. This is not a CP/M parameter.
     * <p>
     * It can be larger than {@link #spt} when CP/M does not use every sector of a track. For example, emuStudio's
     * {@code cpm1-simh} profile uses 26 of the 32 sectors of an Altair 8" track.
     */
    public final int driveSpt;

    /**
     * SPT: 128-byte records per logical track.
     * <p>
     * A logical track is what the BIOS calls a track. On double-sided disks it can cover one side or both sides of
     * a cylinder, depending on the BIOS.
     */
    public final int spt;

    /**
     * BSH: block shift. The block size is {@code 128 << BSH} bytes; valid values are 3 (1 KiB) to 7 (16 KiB).
     */
    public final int bsh;

    /**
     * BLM: block mask, {@code 2^BSH - 1}. A block holds {@code BLM + 1} records.
     */
    public final int blm;

    /**
     * EXM: extent mask. One directory entry describes {@code EXM + 1} logical extents of 16 KiB each.
     * <p>
     * CP/M 1.4 had one 16 KiB extent per entry. CP/M 2.2 kept the 16 KiB logical extent, so that programs using
     * the FCB extent number still work, but lets one directory entry cover up to 16 of them. The entry's EX field
     * then holds the number of the last logical extent it covers:
     * <ul>
     *   <li>records in an entry: {@code (EX & EXM) * 128 + RC}</li>
     *   <li>index of the entry within the file: {@code (32 * S2 + EX) / (EXM + 1)}</li>
     * </ul>
     * By default EXM is the largest value allowed for the block size and DSM: {@code 2^(BSH - 3) - 1} if DSM is
     * at most 255, otherwise {@code 2^(BSH - 4) - 1}. A smaller value is valid as long as it has the form
     * {@code 2^n - 1}; the entry then uses only some of its block pointers. A BIOS can choose that, so the catalog
     * can override EXM. DeRamp CP/M 3 images, for example, use EXM 0 with 2 KiB blocks.
     */
    public final byte exm;

    /**
     * DSM: highest block number. The data area has {@code DSM + 1} blocks, including the directory blocks.
     * If DSM is above 255, block pointers in directory entries take two bytes.
     */
    public final int dsm;

    /**
     * DRM: highest directory entry number. The directory has {@code DRM + 1} entries of 32 bytes.
     */
    public final int drm;

    /**
     * AL0: high byte of the directory allocation bitmap.
     * <p>
     * AL0 and AL1 form a 16-bit bitmap. Bit 7 of AL0 is block 0 and bit 0 of AL1 is block 15. Each set bit reserves
     * a block for the directory, so the directory can use only blocks 0–15. For example, {@code C0h 00h} reserves
     * blocks 0 and 1.
     */
    public final int al0;

    /**
     * AL1: low byte of the directory allocation bitmap; see {@link #al0}.
     */
    public final int al1;

    /**
     * OFS: number of reserved tracks before block 0.
     * <p>
     * Reserved tracks usually hold the boot loader and the CP/M system (CCP, BDOS and BIOS), which is loaded from
     * there at cold and warm boot.
     */
    public final int ofs;

    /**
     * Creates a DPB with the largest EXM allowed for the block size and DSM.
     *
     * @param driveSpt raw sectors per track in the image
     * @param spt      records per logical track
     * @param bsh      block shift, 3–7
     * @param blm      block mask, 7–127; expected to be {@code 2^BSH - 1}
     * @param dsm      highest block number
     * @param drm      highest directory entry number
     * @param al0      directory allocation bitmap, high byte
     * @param al1      directory allocation bitmap, low byte
     * @param ofs      reserved tracks
     * @throws IllegalArgumentException if BSH or BLM is out of range, or if BSH is 3 (1 KiB blocks) and DSM is above
     *                                  255, which CP/M does not support
     */
    public DiskParameterBlock(int driveSpt, int spt, int bsh, int blm, int dsm, int drm, int al0, int al1, int ofs) {
        this(driveSpt, spt, bsh, blm, dsm, drm, al0, al1, ofs, OptionalInt.empty());
    }

    private DiskParameterBlock(int driveSpt, int spt, int bsh, int blm, int dsm, int drm, int al0, int al1, int ofs,
                               OptionalInt configuredExm) {
        if (bsh < 3 || bsh > 7) {
            throw new IllegalArgumentException("Invalid BSH");
        }
        if (blm < 7 || blm > 127) {
            throw new IllegalArgumentException("Invalid BLM");
        }

        int extentShift = bsh - (dsm <= 255 ? 3 : 4);
        if (extentShift < 0) {
            throw new IllegalArgumentException("For given BSH, DSM must be < 256");
        }
        int maximumExm = (1 << extentShift) - 1;
        int exm = configuredExm.orElse(maximumExm);
        if (exm < 0 || exm > maximumExm || (exm & (exm + 1)) != 0) {
            throw new IllegalArgumentException("Invalid EXM");
        }
        this.exm = (byte) exm;

        this.driveSpt = driveSpt;
        this.spt = spt;
        this.bsh = bsh;
        this.blm = blm;
        this.dsm = dsm;
        this.drm = drm;
        this.al0 = al0;
        this.al1 = al1;
        this.ofs = ofs;
    }

    /**
     * Creates a DPB from BSH. BLM is derived as {@code 2^BSH - 1}.
     *
     * @param driveSpt raw sectors per track in the image
     * @param spt      records per logical track
     * @param bsh      block shift, 3–7
     * @param dsm      highest block number
     * @param drm      highest directory entry number
     * @param al0      directory allocation bitmap, high byte
     * @param al1      directory allocation bitmap, low byte
     * @param ofs      reserved tracks
     * @return disk parameter block
     * @throws IllegalArgumentException if the values break CP/M limits
     */
    public static DiskParameterBlock fromBSH(int driveSpt, int spt, int bsh, int dsm, int drm, int al0, int al1, int ofs) {
        return new DiskParameterBlock(
                driveSpt, spt, bsh, (1 << bsh) - 1, dsm, drm, al0, al1, ofs
        );
    }

    /**
     * Creates a DPB from BLM. BSH is derived as {@code log2(BLM + 1)}.
     *
     * @param driveSpt raw sectors per track in the image
     * @param spt      records per logical track
     * @param blm      block mask, {@code 2^n - 1} from 7 to 127
     * @param dsm      highest block number
     * @param drm      highest directory entry number
     * @param al0      directory allocation bitmap, high byte
     * @param al1      directory allocation bitmap, low byte
     * @param ofs      reserved tracks
     * @return disk parameter block
     * @throws IllegalArgumentException if the values break CP/M limits
     */
    public static DiskParameterBlock fromBLM(int driveSpt, int spt, int blm, int dsm, int drm, int al0, int al1, int ofs) {
        return new DiskParameterBlock(
                driveSpt, spt, blockShift(blm), blm, dsm, drm, al0, al1, ofs
        );
    }

    private static int blockShift(int blm) {
        return (int) (Math.log(blm + 1) / Math.log(2));
    }

    // Reads [format.dpb]. Either bsh or blm is required; exm is optional. Package-private to keep night-config
    // out of the public API.
    static DiskParameterBlock fromConfig(Config config) {
        int driveSpt = config.get("driveSpt");
        int spt = config.get("spt");
        OptionalInt bsh = config.getOptionalInt("bsh");
        OptionalInt blm = config.getOptionalInt("blm");
        int dsm = config.get("dsm");
        int drm = config.get("drm");
        int al0 = config.getInt("al0") & 0xFF;
        int al1 = config.getInt("al1") & 0xFF;
        int ofs = config.get("ofs");

        int blockShift = bsh.orElseGet(() -> blockShift(blm.orElseThrow()));
        int blockMask = bsh.isPresent() ? (1 << blockShift) - 1 : blm.orElseThrow();
        return new DiskParameterBlock(
                driveSpt, spt, blockShift, blockMask, dsm, drm, al0, al1, ofs, config.getOptionalInt("exm")
        );
    }

    @Override
    public String toString() {
        return "DPB:\n" +
                "  driveSpt=" + driveSpt + "\n" +
                "  spt=" + spt + "\n" +
                "  bsh=" + bsh + "\n" +
                "  blm=" + blm + "\n" +
                "  exm=" + exm + "\n" +
                "  dsm=" + dsm + "\n" +
                "  drm=" + drm + "\n" +
                "  al0=" + (Integer.toBinaryString(al0 & 0xFF)) + "\n" +
                "  al1=" + (Integer.toBinaryString(al1 & 0xFF)) + "\n" +
                "  ofs=" + ofs + "\n";
    }
}
