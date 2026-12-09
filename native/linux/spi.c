//Raspberry PI SPI

#include <unistd.h>
#include <fcntl.h>
#include <sys/ioctl.h>
#include <linux/spi/spidev.h>

static int file_spi = 0;

static uint8_t spi_mode = SPI_MODE_0;   // CPOL = 0, CPHA = 0
static uint8_t spi_bits = 8;            // 8 bits per word
static unsigned long spi_speed;

static char spi_rx[32];
static char spi_tx[32];

jboolean spiOpen(jint speed)
{
  if ((file_spi = open("/dev/spidev0.0", O_RDWR)) < 0)
  {
    printf("Failed to open the SPI bus.\n");
    return JNI_FALSE;
  }

  spi_speed = speed;

  if (ioctl(file_spi, SPI_IOC_WR_MODE, &spi_mode) < 0 ||
      ioctl(file_spi, SPI_IOC_WR_BITS_PER_WORD, &spi_bits) < 0 ||
      ioctl(file_spi, SPI_IOC_WR_MAX_SPEED_HZ, &spi_speed) < 0)
  {
    printf("Failed to configure SPI parameters.\n");
    close(file_spi);
    return JNI_FALSE;
  }

  return JNI_TRUE;
}

jboolean spiClose() {
  if (file_spi == 0) return JNI_FALSE;
  close(file_spi);
  file_spi = 0;
  return JNI_TRUE;
}

jboolean spiWriteRead(jbyte* buf, jint bufsiz)
{
  if (bufsiz > 32) return JNI_FALSE;

  struct spi_ioc_transfer tr = {
    .tx_buf = (uintptr_t)spi_tx,
    .rx_buf = (uintptr_t)spi_rx,
    .len = (uint32_t)bufsiz,
    .speed_hz = (uint32_t)spi_speed,
    .delay_usecs = 0,
    .bits_per_word = spi_bits,
  };

  //copy buf to tx
  memcpy(spi_tx, buf, bufsiz);

  if (ioctl(file_spi, SPI_IOC_MESSAGE(1), &tr) < 1) {
    printf("SPI transfer failed.\n");
    close(file_spi);
    return JNI_FALSE;
  }

  //copy rx to buf
  memcpy(buf, spi_rx, bufsiz);

  return JNI_TRUE;
}

extern "C" {
  JNIEXPORT jboolean (*_spiOpen)(int) = &spiOpen;
  JNIEXPORT jboolean (*_spiClose)() = &spiClose;
  JNIEXPORT jboolean (*_spiWriteRead)(jbyte*, jint) = &spiWriteRead;

  JNIEXPORT jboolean SPIAPIinit() {return JNI_TRUE;}
}
