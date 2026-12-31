#!/bin/bash

#
# Create jfLinux from scratch
#
# NOTE:Make sure to change ARCH to amd64 for 64bit systems
# Valid options are : i386 and amd64
# i686 (HOSTTYPE) is not valid
#
# SEE: https://help.ubuntu.com/community/LiveCDCustomizationFromScratch
#

ARCH=amd64

case "$ARCH" in
  amd64)
    GRUB_TARGET=x86_64-efi
    EFI_BOOT=BOOTX64.EFI
    GRUB_PACKAGE=grub-efi-amd64-bin
    ;;
  i386)
    GRUB_TARGET=i386-efi
    EFI_BOOT=BOOTIA32.EFI
    GRUB_PACKAGE=grub-efi-ia32-bin
    ;;
  *)
    echo "Unsupported UEFI architecture: $ARCH"
    exit 1
    ;;
esac

cp /etc/os-release /tmp
chmod +x /tmp/os-release
. /tmp/os-release
rm /tmp/os-release
RELEASE=${VERSION_CODENAME//\"/}
VERSION=${VERSION_ID//\"/}

IMAGE_LABEL="jfLinux \(u$VERSION\) $ARCH"

if [ ! -x /usr/bin/findreplace ]; then
  echo Please install JavaForce!
  exit
fi

findreplace RELEASE $RELEASE default.sources.list

if [ ! -x /usr/sbin/debootstrap ]; then
  sudo apt-get install --yes debootstrap
fi
if [ ! -x /usr/bin/mksquashfs ]; then
  sudo apt-get install --yes squashfs-tools
fi

mkdir -p ~/.work/chroot
sudo mkdir -p ~/.work/chroot/etc/sudoers.d
sudo mkdir -p ~/.work/chroot/etc/jconfig.d

sudo cp chroot.sh ~/.work/chroot
cp default.sources.list ~/.work
cp /etc/apt/sources.list ~/.work
cp interfaces ~/.work
cp nsswitch.conf ~/.work
cp hosts ~/.work
cp hostname ~/.work
cp network.xml ~/.work
cp resolv.conf ~/.work

cd ~/.work

if [ ! -f chroot/bin/bash ]; then
  sudo debootstrap --arch=$ARCH $RELEASE chroot
fi

MAKEBACKUP=false
if [ "$MAKEBACKUP" = "true" ]; then
  #Note:copy ~/.work to a backup so you only have to do debootstrap once
  echo Make a backup of ~/.work \(use sudo - some files are owned by root\)
  exit
fi

#these are temp - fixed later
sudo cp /etc/hosts chroot/etc/hosts
sudo cp /etc/resolv.conf chroot/etc/resolv.conf
#NOTE:If your repo is not up to date you may have problems. If that occurs
#     copy default.sources.list instead.  The kernel can cause problems.
sudo cp sources.list chroot/etc/apt/sources.list

sudo mount --bind /dev chroot/dev
sudo mount --bind /proc chroot/proc
sudo mount --bind /sys chroot/sys

#run 'chroot' on folder 'chroot' with script '/chroot.sh'
sudo chroot chroot /chroot.sh $ARCH

sudo umount chroot/dev
sudo umount chroot/proc
sudo umount chroot/sys

#patch some files
sudo cp -f interfaces chroot/etc/network
sudo cp -f nsswitch.conf chroot/etc
sudo cp -f hosts chroot/etc
sudo cp -f network.xml chroot/etc/jconfig.d
sudo cp -f hostname chroot/etc
sudo cp -f resolv.conf chroot/etc

sudo rm -f chroot/chroot.sh

sudo umount -lf chroot/dev

#reset back to default sources after chroot
sudo cp default.sources.list chroot/etc/apt/sources.list

#install needed UEFI ISO creation tools

sudo apt-get install --yes "$GRUB_PACKAGE" dosfstools mtools squashfs-tools xorriso

mkdir -p image/{casper,boot/grub,EFI/BOOT}

for file in chroot/boot/vmlinuz-*; do sudo cp $file image/casper/vmlinuz; done

for file in chroot/boot/initrd.img-*; do sudo cp $file image/casper/initrd.gz; done

cat > image/boot/grub/grub.cfg <<'EOF'
set timeout=30
set default=0

search --no-floppy --set=root --file /casper/vmlinuz

menuentry "Start or install jfLinux" {
  linux /casper/vmlinuz boot=casper quiet splash --
  initrd /casper/initrd.gz
}

menuentry "Check CD for defects" {
  linux /casper/vmlinuz boot=casper integrity-check quiet splash --
  initrd /casper/initrd.gz
}
EOF

grub-mkstandalone \
  --format="$GRUB_TARGET" \
  --output="image/EFI/BOOT/$EFI_BOOT" \
  --locales="" \
  --fonts="" \
  --modules="part_gpt part_msdos fat iso9660 normal boot linux search search_fs_file configfile" \
  "boot/grub/grub.cfg=image/boot/grub/grub.cfg"

dd if=/dev/zero of=image/boot/efi.img bs=1M count=4 status=none
mkfs.vfat -F 12 image/boot/efi.img
mmd -i image/boot/efi.img ::/EFI ::/EFI/BOOT
mcopy -i image/boot/efi.img "image/EFI/BOOT/$EFI_BOOT" ::/EFI/BOOT/

#create CD manifest

sudo chroot chroot dpkg-query -W --showformat='${Package} ${Version}\n' | sudo tee image/casper/filesystem.manifest
sudo cp -v image/casper/filesystem.manifest image/casper/filesystem.manifest-desktop
REMOVE='casper user-setup discover1 xresprobe os-prober'
for i in $REMOVE
do
        sudo sed -i "/${i}/d" image/casper/filesystem.manifest-desktop
done

#fix permissions/ownership

sudo chmod 0644 image/casper/*
sudo chown $USER:$USER image/casper/*

#compress chroot

if [ -f image/casper/filesystem.squashfs ]; then
  sudo rm image/casper/filesystem.squashfs
fi
sudo mksquashfs chroot image/casper/filesystem.squashfs

#write filesystem.size

printf $(sudo du -sx --block-size=1 chroot | cut -f1) > image/casper/filesystem.size

#calc MD5

cd image
find . -type f -print0 | xargs -0 md5sum | grep -v "\./md5sum.txt" > md5sum.txt
cd ..

#create the image

if [ -f jflinux.iso ]; then
  sudo rm -f jflinux.iso
fi

cd image
sudo xorriso -as mkisofs -r -V "$IMAGE_LABEL" -cache-inodes -J -l \
  -eltorito-alt-boot -e boot/efi.img -no-emul-boot \
  -isohybrid-gpt-basdat -o ../jflinux.iso .
cd ..
