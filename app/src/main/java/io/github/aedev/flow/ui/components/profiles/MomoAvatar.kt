package io.github.aedev.flow.ui.components.profiles

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale

/** momo 粉色头像(X Lite 同款原图,内嵌避免二进制推送污染)。 */
@Composable
internal fun MomoAvatarImage(modifier: Modifier = Modifier) {
    val bitmap =
        remember {
            val bytes = Base64.decode(MOMO_AVATAR_BASE64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.fillMaxSize(),
        )
    }
}

private const val MOMO_AVATAR_BASE64 =
        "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" +
        "TR6TD/6iqsoX9HKovxIX4viFC6WOCZt+R3tqsM/if4C+l856Bj2/8bo+qfyS+AADM54AAKgAAAAADKgAAFAAAFwAAFKS6HIkZznI" +
        "zC/sEDMSM3v247KPsEO8BXinlQAALSgAAAAABUAAAAAAAAABChtNDGtslyQ3zkWS0970/wAQvOnS93UyJMb5t9lDqPSRH+Iq67oP" +
        "dK1alT2+cdjLyfWFtR7SISDQZVe6+iyjud8ioOIvydWeCP2Mp+kYdrXa63qk+NJuAANhygAAVAAAALYPizIhU2mvSw7alSj2falP" +
        "RVbtmozobXzMNs++u/gXpPoJVRzbKqVz/HL/ALtq1wSFctht/VxW+xLZbC9GXzCuTNMtvb7LJn7tHq5ufBce1bc1hbnia4s3qGQP" +
        "IitE1if2S5/qnPzGXBty7LX+MWJfVZpuTkQZy90xVdmUywLz4GYx/UNrJ6Pknx1esAFHWLp3baqbFt6T6ci26oves1FHyCV5WY+b" +
        "4+nEvCZcQvEbE1ycy8dY640AABSoAAKgAALSAAAAAAKgAAAAAAAAAIV4kaDQ1J+D+kK4LQc4ONM/nCn/AIkXow/yjG/EL0lsTac7" +
        "Tbzpfy2jPJWv+8ZNW0j7Npl5lLGjt6409JvcPUx8V7gMGgVWFW6NErEBzWR5TJOo/I+0jxI+0hnDoPOAAK+vnSPGpNS+D9uQnK5c" +
        "Lu83Kxvksq/vDLpLwes0iqdNOSwTGHWalFpFHnVee7q4cOMuQ8vxW0JNR+whXTej25Lo+OX/AHG/q1//ABdOXq2W+wz2kZ+3yzEJ" +
        "0g0+4LOp1x2DS26rVaPcFNV3MwQp9UVS944jYW0sMdheFHhMSmYmtePuimjBqTUmale9YLCq3FJXLWvlatrHg2yPwEXF2YeATBQj" +
        "tAKrW5R6HR63QJ1Ob1KIjL7yDTrHEJIj3hliWP4iRjQyTU13PV7bp9PtAABVtsKtUim1umuU+qQm5cdXUX1fKI+g+0hw0RX3V9Hd" +
        "yQdHl3yVzremL1NDqjnKjq6I7p+DiJJ9GJdXYjYDSXtb0a6Lbfo8zg8+/ZX824XEv/nVMxkmuLS3e2nNjenAxIULo40rTi0H1Fys" +
        "Oay6bdd7mPIWeZTjmbK04fjbMcT6xtrErh2PpHlRGJEzShKiyHUJWthEFKktqw2pxJZY4eYhvT3PL3HHyZNz6XrboNxv0eQ1Of3K" +
        "tKJL7CEqbbX4Mc+Ps4/MJDbN9WxcfB0urx3HPmF71z7h4H7Bx0eWbGtOhP0/dO7pEl5b0yUtGXXKPwkZnsw7fCfSNfc+iyyq+Tjn" +
        "c3ubI+fhcCrN4TTyD+0QnijlCboViAqJym6ULF4SmTfhdRkd4fzboSns4zP0Gv6JCT2RpLty53u5+tcptVz5FwpW9Vm6UpPiUfZx" +
        "9ghFR8pTYAAEAAAqAAAAAAAAAAhXg63m2nWVtuN6xt1CkLR4yT4yHYA5j2CKaNKw5Yt1rsyru/zNUV62mPr5Lbh9Qz7dhefA+uLu" +
        "FBV6ht3tpTgWu4443HiwHZDy28Myc3Fx9uq9Yk12t3rBpFG0c0STPnTZMZW7K84yaUttZzLDNtwVhs482GHGasxdPH3S85vInTNx" +
        "lzvO8atclecsjR58oTvJ9U73ETxGSVF09GPoTvtqZbo/sqk2dTtRAb18x35TNc5x5X4J7Pee0ZNiWrSbPoTdMpbflvPL5x5zxj/L" +
        "oG+FmnVfGXLMOOYAF0INpmtOpXZbkSPR9Ru2HPRLRr15UqSSFEZEfh3xeoUlW5N40S40UusRqFTXFM52UTn9WmQrHAsr5GaEY8RY" +
        "lx+LiPUxDzF+kfXXYOkOXUO5XdSl0mNHhVNGQlJS29nPaR7NpukW3Z0DBkntb2xz5JrhOrNpNTbm6+O5GfiTYq9VNgv716Orj2l0" +
        "kZbSWWJGXJGeIJHW1C/nCA9ro9GRFdjPnvtZSJSzQbJn0kw5g4jHkoPATpQ06ej2+TqT3PowqxUGqbTXJjjWsy9TxhljU3cxum25" +
        "bfiIz+pWJ+zEJ8mXJ4udoaMbpqWkFu45lEcptKmSY0iYh+UjK5qeI9XjjiZbOLpMelzPAhpLEqrVbsqj1Rvv8NGfyXCTgsvQsjIb" +
        "odB43NlrJXcAAC7GCLXxYVt3iz/OcLVzOpNY3ryfBifWLsPESkAP2QKw6Rf1ArHcuqVZiuW9qVamU58obV0IPHafpzecuSJ6AChp" +
        "r7gAAqkAAAAAAAAAEK8ABxcXqy1jnV345j17UaEEbu0h3tXPmltQWXPo4kv/AG2/WLezCr/0aWHfgJLqDnOVGpPPexKfeShZw68z" +
        "xni8nua5ZqoAAFVQAAXQGo8N+Kg0Y0eNetBvmo1Ns1w7nkvR0Z/mMpkjDzaz1pEo03V7uJo+nFH+WVH4jGQjlKU5sVh5k5vTgN3o" +
        "/ofwcs+lUbvkVktd5Th75eHZnMxRae3R450XQarW7EcjxpDDDmpk0SZr83MOLadzJw66DxIsdm0xcChBNHDXcW9b5tORwciFWHXU" +
        "IX1m1qMiUXZgSD+0QnahoU9ZtOPHlP8Ab4GADQXzdNNtOkLqEzfyF5tzRdZvnlfgXhMQ2rrisD9Hysbhm1WyJDnMLVLp/lNqwzJ9" +
        "GJH9pfgFxDy3aFi3tblofyr1Rx9Fy7uTUF07V83Gy5TSouNJ5OUXVR2kY9J2xWIVfoUWsU9zWRpSM6PGT0Gk+0jxI/MOhPi8buuP" +
        "UqpbEAAXYQAAAAAFEgAAqAAAAAAAAAAhXg1l2P7mtWrSPEhvLR9LIeA2Yj+kRzVWTVv+2yetRF+I5keT1tpdoKjbm0TUNvx0Ou/f" +
        "dUr3GQmojmi5Gr0b25/hsdfrQR/iJGOvq8jk8qAABUkABUN0XjUb+mOWho9PWR1pyVKr7UtttHsNKD7eLHp6uzfFdfTT3cqev+Uf" +
        "Sz3Qb39vWxzK+rIkn0l4SxIj8yUeOLcGksu2qbadAYo9Ma4NrfrX1nnNmKz7Tw9GwhuwNa5KS096Kq1Va8xpAsBxhu5YqMkmKvBK" +
        "Z7ZFgW09mfDZt4yw2kaSFUSNJE2k/F7ssq5KVMTy0bl3qvMasn4+kexB9xLwDBkwzTa2+9yYJ4y8gw7lvq6D3PY+jyquOK/Wqi3q" +
        "2W/OZ4I/b9BiztE2g3uTXW7vv+ot3BcqcqmUfq8NXRlIyLMoujYRJ6E47Rd+YMRWccyZ97mzeTg4024y4242hbat4tC+SpPaKhtl" +
        "13RfpCXa8xxfwara9bTH18mO7sLIZ+pH3D6VC4RHdIdqwrxtV+kTMiHFb+M98y6niV5ug+wzGeWppr/qRAK80RXXOm7rtC5+DuWj" +
        "7xef9YaLDBePSe0sT6SMldIsMWRrp7AAAAAAKJAABUAAAAAAAAABCvBG9J3/AKDq30E/voABzcflo9bfisvR5/V7bn+FRf8AaSN4" +
        "ADrU8jXlqAACpInjFffo8/1fOf8AfyP3wAXW+Gv/AIsMcQAUVkAABIBgApqs5KHEAF5Qqed/7m4H+EfwOC2AAXWv+v8AgAACgAAK" +
        "JAABUAAAAAAAAABD/9k="
