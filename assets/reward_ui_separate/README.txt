Reward collection UI - separated PNG assets

01_reward_banner_with_laurel.png : top reward banner, laurels and top coin stack
02-05_flying_coin_*.png          : independent coin sprites for transfer animation
06_wallet_coin_stacks_platform.png: wallet, side coin stacks and platform artwork
07_wallet_balance_panel.png      : blue/gold wallet balance frame
08_coins_added_confirmation.png  : green confirmation button
09_wallet_icon.png               : wallet icon sprite
10_radiant_background.png        : clean reusable radiant background

Note: Text in the banner and confirmation artwork is baked into those PNGs.
For production, render dynamic reward amount and wallet balances as native text above the artwork.
The source image is a flattened reference; the PNGs are separated by carefully cropped alpha masks,
so some assets may need minor edge-mask refinement before final game integration.
