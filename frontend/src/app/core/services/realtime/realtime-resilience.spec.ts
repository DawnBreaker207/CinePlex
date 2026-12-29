import { ZombieSocketWatchdog } from './realtime-resilience';

describe('ZombieSocketWatchdog', () => {
  beforeEach(() => {
    jasmine.clock().install();
  });

  afterEach(() => {
    jasmine.clock().uninstall();
  });

  it('triggers onZombie when silent past timeout', () => {
    const onZombie = jasmine.createSpy('onZombie');
    const watchdog = new ZombieSocketWatchdog(45_000, onZombie);

    watchdog.start();
    jasmine.clock().tick(44_999);
    expect(onZombie).not.toHaveBeenCalled();

    jasmine.clock().tick(2);
    expect(onZombie).toHaveBeenCalledTimes(1);
    watchdog.stop();
  });

  it('resets timeout on touch()', () => {
    const onZombie = jasmine.createSpy('onZombie');
    const watchdog = new ZombieSocketWatchdog(45_000, onZombie);

    watchdog.start();
    jasmine.clock().tick(30_000);
    watchdog.touch();
    jasmine.clock().tick(30_000);
    expect(onZombie).not.toHaveBeenCalled();

    jasmine.clock().tick(15_001);
    expect(onZombie).toHaveBeenCalledTimes(1);
    watchdog.stop();
  });

  it('does not fire after stop()', () => {
    const onZombie = jasmine.createSpy('onZombie');
    const watchdog = new ZombieSocketWatchdog(10_000, onZombie);

    watchdog.start();
    watchdog.stop();
    jasmine.clock().tick(20_000);
    expect(onZombie).not.toHaveBeenCalled();
  });
});
